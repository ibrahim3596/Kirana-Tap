-- 010_security_and_atomic_billing.sql
-- Hardens RLS against staff financial tampering & catalog deletion, adds a
-- transactional prepaid billing RPC (FOR UPDATE row lock), enforces Solo Pro
-- seat limits, prevents infinite trial resets, and adds missing sync indexes.

-- ============================================================================
-- 1. Transactional prepaid billing RPC (eliminates stranding & lost-update race)
-- ============================================================================
create or replace function public.apply_razorpay_prepaid_payment(
    p_payment_id text,
    p_order_id text,
    p_shop_id uuid,
    p_plan_code text,
    p_amount_paise integer,
    p_duration_days integer,
    p_source text,
    p_event_id text default null,
    p_event_created_at timestamptz default null
)
returns table(applied boolean, subscription jsonb)
language plpgsql
security definer
set search_path = public
as $$
declare
    v_sub public.shop_subscriptions;
    v_now timestamptz := now();
    v_base timestamptz;
    v_new_end timestamptz;
    v_effective_plan text := p_plan_code;
    v_inserted text;
begin
    insert into public.applied_razorpay_payments
        (payment_id, order_id, shop_id, plan_code, amount_paise, source)
    values
        (p_payment_id, p_order_id, p_shop_id, p_plan_code, p_amount_paise, p_source)
    on conflict (payment_id) do nothing
    returning payment_id into v_inserted;

    if v_inserted is null then
        select * into v_sub from public.shop_subscriptions where shop_id = p_shop_id;
        return query select false, to_jsonb(v_sub);
        return;
    end if;

    -- Ensure subscription row exists, then lock it to serialize concurrent renewals
    insert into public.shop_subscriptions (shop_id, plan_code, status)
    values (p_shop_id, 'trial', 'trial')
    on conflict (shop_id) do nothing;

    select * into v_sub
    from public.shop_subscriptions
    where shop_id = p_shop_id
    for update;

    v_base := case
        when v_sub.status = 'active' and v_sub.current_period_end > v_now then v_sub.current_period_end
        else v_now
    end;
    v_new_end := v_base + make_interval(days => p_duration_days);

    -- Preserve active Family Pro tier if a Solo order is ever processed mid-term
    if v_sub.status = 'active'
       and v_sub.current_period_end > v_now
       and v_sub.plan_code in ('monthly_199', 'annual_1999')
       and p_plan_code in ('solo_monthly_99', 'solo_annual_999') then
        v_effective_plan := v_sub.plan_code;
    end if;

    update public.shop_subscriptions
    set plan_code = v_effective_plan,
        status = 'active',
        current_period_end = v_new_end,
        grace_until = v_new_end + interval '7 days',
        last_payment_id = p_payment_id,
        last_webhook_event_id = coalesce(p_event_id, last_webhook_event_id),
        last_webhook_created_at = greatest(last_webhook_created_at, p_event_created_at),
        updated_at = v_now
    where shop_id = p_shop_id
    returning * into v_sub;

    return query select true, to_jsonb(v_sub);
end;
$$;

revoke execute on function public.apply_razorpay_prepaid_payment(
    text, text, uuid, text, integer, integer, text, text, timestamptz
) from public, anon, authenticated;
grant execute on function public.apply_razorpay_prepaid_payment(
    text, text, uuid, text, integer, integer, text, text, timestamptz
) to service_role;

-- ============================================================================
-- 2. Restrict DELETE on products, product_barcodes, and customers to shop owners
-- ============================================================================
drop policy if exists "products_member_all" on public.products;
drop policy if exists "products_member_select" on public.products;
drop policy if exists "products_member_insert" on public.products;
drop policy if exists "products_member_update" on public.products;
drop policy if exists "shop_owners_delete_products" on public.products;
create policy "products_member_select" on public.products
    for select using (public.is_shop_member(shop_id));
create policy "products_member_insert" on public.products
    for insert with check (public.is_shop_member(shop_id));
create policy "products_member_update" on public.products
    for update using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "shop_owners_delete_products" on public.products
    for delete using (public.is_shop_owner(shop_id));

drop policy if exists "product_barcodes_member_all" on public.product_barcodes;
drop policy if exists "product_barcodes_member_select" on public.product_barcodes;
drop policy if exists "product_barcodes_member_insert" on public.product_barcodes;
drop policy if exists "product_barcodes_member_update" on public.product_barcodes;
drop policy if exists "shop_owners_delete_product_barcodes" on public.product_barcodes;
create policy "product_barcodes_member_select" on public.product_barcodes
    for select using (public.is_shop_member(shop_id));
create policy "product_barcodes_member_insert" on public.product_barcodes
    for insert with check (public.is_shop_member(shop_id));
create policy "product_barcodes_member_update" on public.product_barcodes
    for update using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "shop_owners_delete_product_barcodes" on public.product_barcodes
    for delete using (public.is_shop_owner(shop_id));

drop policy if exists "customers_member_all" on public.customers;
drop policy if exists "customers_member_select" on public.customers;
drop policy if exists "customers_member_insert" on public.customers;
drop policy if exists "customers_member_update" on public.customers;
drop policy if exists "shop_owners_delete_customers" on public.customers;
create policy "customers_member_select" on public.customers
    for select using (public.is_shop_member(shop_id));
create policy "customers_member_insert" on public.customers
    for insert with check (public.is_shop_member(shop_id));
create policy "customers_member_update" on public.customers
    for update using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "shop_owners_delete_customers" on public.customers
    for delete using (public.is_shop_owner(shop_id));

-- ============================================================================
-- 3. Prevent staff tampering on financial & append-only tables while keeping
--    idempotent UPSERT sync retries working seamlessly
-- ============================================================================
create or replace function public.guard_staff_sale_bills_update()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    -- Service role / SQL editor or shop owner: allow full updates
    if auth.uid() is null or public.is_shop_owner(old.shop_id) then
        return new;
    end if;

    -- Staff may only settle an unpaid Udhaar bill (is_credit_paid false -> true)
    -- or perform an idempotent retry with identical financial columns.
    if new.shop_id is distinct from old.shop_id
       or new.id is distinct from old.id
       or new.bill_number is distinct from old.bill_number
       or new.created_at_ms is distinct from old.created_at_ms
       or new.method is distinct from old.method
       or new.subtotal_paise is distinct from old.subtotal_paise
       or new.discount_paise is distinct from old.discount_paise
       or new.total_paise is distinct from old.total_paise
       or new.profit_paise is distinct from old.profit_paise
       or new.customer_id is distinct from old.customer_id
       or (old.is_credit_paid = true and new.is_credit_paid = false) then
        raise exception 'Only shop owners can modify bill financial fields';
    end if;

    return new;
end;
$$;

drop trigger if exists trg_guard_staff_sale_bills_update on public.sale_bills;
create trigger trg_guard_staff_sale_bills_update
    before update on public.sale_bills
    for each row execute function public.guard_staff_sale_bills_update();

create or replace function public.guard_staff_append_only_update()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if auth.uid() is null or public.is_shop_owner(old.shop_id) then
        return new;
    end if;

    -- Allow idempotent UPSERT retries where row content is unchanged; block tampering.
    if to_jsonb(new) is distinct from to_jsonb(old) then
        raise exception 'Only shop owners can modify existing financial or ledger records';
    end if;

    return new;
end;
$$;

drop trigger if exists trg_guard_staff_stock_movements_update on public.stock_movements;
create trigger trg_guard_staff_stock_movements_update
    before update on public.stock_movements
    for each row execute function public.guard_staff_append_only_update();

drop trigger if exists trg_guard_staff_ledger_update on public.customer_ledger_entries;
create trigger trg_guard_staff_ledger_update
    before update on public.customer_ledger_entries
    for each row execute function public.guard_staff_append_only_update();

drop trigger if exists trg_guard_staff_bill_lines_update on public.sale_bill_lines;
create trigger trg_guard_staff_bill_lines_update
    before update on public.sale_bill_lines
    for each row execute function public.guard_staff_append_only_update();

drop trigger if exists trg_guard_staff_returns_update on public.returns;
create trigger trg_guard_staff_returns_update
    before update on public.returns
    for each row execute function public.guard_staff_append_only_update();

drop trigger if exists trg_guard_staff_expenses_update on public.expenses;
create trigger trg_guard_staff_expenses_update
    before update on public.expenses
    for each row execute function public.guard_staff_append_only_update();

-- ============================================================================
-- 4. Enforce Solo Pro seat limit in create_shop_invite & join_shop_by_code
-- ============================================================================
create or replace function public.create_shop_invite(
    p_shop_id uuid,
    p_ttl_hours integer default 24
)
returns public.shop_invites
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
    v_uid uuid := auth.uid();
    v_ttl integer;
    v_code text;
    v_expires timestamptz;
    v_attempts integer := 0;
    v_invite public.shop_invites;
begin
    if v_uid is null or not public.is_shop_owner(p_shop_id) then
        raise exception 'Only shop owners can create invites.';
    end if;

    if exists (
        select 1 from public.shop_subscriptions
        where shop_id = p_shop_id
          and status = 'active'
          and plan_code in ('solo_monthly_99', 'solo_annual_999')
          and current_period_end > now()
    ) then
        raise exception 'Upgrade to Family Pro to invite family or staff members.';
    end if;

    v_ttl := greatest(1, least(coalesce(p_ttl_hours, 24), 72));
    v_expires := now() + make_interval(hours => v_ttl);

    loop
        v_attempts := v_attempts + 1;
        if v_attempts > 10 then
            raise exception 'Could not generate unique invite code.';
        end if;
        v_code := upper(encode(gen_random_bytes(5), 'hex'));
        begin
            insert into public.shop_invites (code, shop_id, created_by, expires_at)
            values (v_code, p_shop_id, v_uid, v_expires)
            returning * into v_invite;
            exit;
        exception when unique_violation then
            -- Retry on collision
        end;
    end loop;

    return v_invite;
end;
$$;

create or replace function public.join_shop_by_code(
    p_code text,
    p_display_name text default 'Family member',
    p_phone text default ''
)
returns public.shops
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_invite public.shop_invites;
    v_shop public.shops;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    select * into v_invite
    from public.shop_invites
    where code = upper(trim(p_code))
      and revoked_at is null
      and used_at is null
      and expires_at > now()
    for update;

    if not found then
        raise exception 'Invite code is invalid, expired, used, or revoked';
    end if;

    -- Do not burn invite code if caller is already a member of this shop
    if exists (
        select 1 from public.shop_members
        where shop_id = v_invite.shop_id and user_id = v_uid
    ) then
        select * into v_shop from public.shops where id = v_invite.shop_id;
        return v_shop;
    end if;

    if exists (
        select 1 from public.shop_subscriptions
        where shop_id = v_invite.shop_id
          and status = 'active'
          and plan_code in ('solo_monthly_99', 'solo_annual_999')
          and current_period_end > now()
    ) then
        raise exception 'This shop is on Solo Pro. Upgrade to Family Pro to add members.';
    end if;

    insert into public.shop_members (shop_id, user_id, role, display_name, phone)
    values (v_invite.shop_id, v_uid, 'staff', coalesce(nullif(trim(p_display_name), ''), 'Family member'), trim(p_phone))
    on conflict (shop_id, user_id) do nothing;

    update public.shop_invites
    set used_by = coalesce(used_by, v_uid),
        used_at = coalesce(used_at, now())
    where code = v_invite.code;

    select * into v_shop from public.shops where id = v_invite.shop_id;
    return v_shop;
end;
$$;

revoke execute on function public.create_shop_invite(uuid, integer) from public, anon;
grant execute on function public.create_shop_invite(uuid, integer) to authenticated;
revoke execute on function public.join_shop_by_code(text, text, text) from public, anon;
grant execute on function public.join_shop_by_code(text, text, text) to authenticated;

-- ============================================================================
-- 5. Prevent blank names, duplicate-shop race, and infinite 15-day trial reset
-- ============================================================================
create or replace function public.create_shop_and_join(
    p_name text,
    p_phone text default '',
    p_header text default '',
    p_footer text default '',
    p_display_name text default 'Owner'
)
returns public.shops
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_clean_name text := trim(coalesce(p_name, ''));
    v_shop public.shops;
    v_has_prior_shop boolean := false;
    v_trial_end timestamptz;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;
    if v_clean_name = '' then
        raise exception 'Shop name is required';
    end if;

    -- Serialize concurrent shop creation calls for the same user
    perform pg_advisory_xact_lock(hashtext(v_uid::text));

    -- Reuse existing shop owned by this user with matching name
    select s.* into v_shop
    from public.shops s
    inner join public.shop_members sm
        on sm.shop_id = s.id
       and sm.user_id = v_uid
       and sm.role = 'owner'
    left join public.shop_subscriptions sub
        on sub.shop_id = s.id
    where lower(trim(s.name)) = lower(v_clean_name)
    order by
        case when sub.status = 'active' then 0 else 1 end asc,
        s.created_at asc
    limit 1;

    if found then
        return v_shop;
    end if;

    -- Only grant one 15-day free trial per owner account; subsequent shops start on free tier
    select exists (
        select 1
        from public.shops s
        where s.created_by = v_uid
    ) into v_has_prior_shop;

    v_trial_end := case
        when v_has_prior_shop then now()
        else now() + interval '15 days'
    end;

    insert into public.shops (name, phone, receipt_header, receipt_footer, created_by)
    values (v_clean_name, trim(coalesce(p_phone, '')), trim(coalesce(p_header, '')), trim(coalesce(p_footer, '')), v_uid)
    returning * into v_shop;

    insert into public.shop_members (shop_id, user_id, role, display_name, phone)
    values (v_shop.id, v_uid, 'owner', coalesce(nullif(trim(p_display_name), ''), 'Owner'), trim(coalesce(p_phone, '')))
    on conflict (shop_id, user_id) do nothing;

    insert into public.shop_subscriptions (shop_id, plan_code, status, trial_ends_at)
    values (v_shop.id, 'trial', 'trial', v_trial_end)
    on conflict (shop_id) do nothing;

    return v_shop;
end;
$$;

revoke execute on function public.create_shop_and_join(text, text, text, text, text) from public, anon;
grant execute on function public.create_shop_and_join(text, text, text, text, text) to authenticated;

-- ============================================================================
-- 6. Missing sync & foreign-key indexes + drop redundant index
-- ============================================================================
create index if not exists idx_products_shop_updated on public.products (shop_id, updated_at_ms);
create index if not exists idx_product_barcodes_shop_updated on public.product_barcodes (shop_id, updated_at_ms);
create index if not exists idx_customers_shop_updated on public.customers (shop_id, updated_at_ms);
create index if not exists idx_returns_shop_time on public.returns (shop_id, created_at_ms);
create index if not exists idx_expenses_shop_time on public.expenses (shop_id, created_at_ms);
create index if not exists idx_shop_members_user_id on public.shop_members (user_id);
create index if not exists idx_shop_invites_shop_id on public.shop_invites (shop_id);
create index if not exists idx_shops_created_by on public.shops (created_by);
create index if not exists idx_razorpay_webhook_events_shop_id on public.razorpay_webhook_events (shop_id);
drop index if exists public.idx_shop_subscriptions_razorpay_sub_id;
