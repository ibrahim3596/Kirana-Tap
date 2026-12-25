-- 012_wave4_hardening.sql
-- Wave 4 Supabase backend hardening (idempotent):
-- 1) Fix guard_staff_sale_bills_update column names to match sale_bills schema
-- 2) Harden apply_razorpay_prepaid_payment against cross-tier day stacking &
--    cross-shop duplicate payment_id replay
-- 3) Replace Solo-only deny check in create_shop_invite & join_shop_by_code
--    with an explicit active/grace Family Pro or active Trial allow-list
-- 4) Add BEFORE UPDATE triggers guarding shops (id, created_by, created_at)
--    and products (selling_price_paise, unit_cost_paise, mrp_paise, archived)
-- 5) Add atomic delete_user_account_data(uuid) RPC for service_role
-- 6) Prune checkout_rate_limits globally (>1h) in check_and_record_checkout_rate_limit
-- 7) Namespace create_shop_and_join advisory lock key
-- 8) Drop catch-22 shop_owners_insert_own_shops policy on public.shops

-- ============================================================================
-- 1. Fix guard_staff_sale_bills_update to reference actual sale_bills columns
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
       or new.number is distinct from old.number
       or new.method is distinct from old.method
       or new.total_paise is distinct from old.total_paise
       or new.discount_paise is distinct from old.discount_paise
       or new.profit_paise is distinct from old.profit_paise
       or new.customer_id is distinct from old.customer_id
       or new.date_label is distinct from old.date_label
       or new.time_label is distinct from old.time_label
       or new.created_at_ms is distinct from old.created_at_ms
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

-- ============================================================================
-- 2. Fix apply_razorpay_prepaid_payment:
--    - Verify duplicate payment_id belongs to the same shop_id
--    - Eliminate Solo -> Family cross-tier day-stacking loophole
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
    v_existing_shop_id uuid;
    v_new_is_family boolean := p_plan_code in ('monthly_199', 'annual_1999');
    v_existing_is_family boolean;
begin
    insert into public.applied_razorpay_payments
        (payment_id, order_id, shop_id, plan_code, amount_paise, source)
    values
        (p_payment_id, p_order_id, p_shop_id, p_plan_code, p_amount_paise, p_source)
    on conflict (payment_id) do nothing
    returning payment_id into v_inserted;

    if v_inserted is null then
        select shop_id into v_existing_shop_id
        from public.applied_razorpay_payments
        where payment_id = p_payment_id;

        if v_existing_shop_id is distinct from p_shop_id then
            raise exception 'Payment % is already applied to a different shop', p_payment_id;
        end if;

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

    v_existing_is_family := v_sub.plan_code in ('monthly_199', 'annual_1999');

    -- Only stack onto current_period_end when active & unexpired AND either:
    --   - the new plan is not Family (e.g., Solo renewal or Family->Solo blocked upstream), OR
    --   - the existing plan is already Family (Family renewal).
    -- Upgrading Solo -> Family starts from now() so ₹99 Solo days are not converted into ₹199 Family days.
    v_base := case
        when v_sub.status = 'active'
             and v_sub.current_period_end > v_now
             and (not v_new_is_family or v_existing_is_family)
            then v_sub.current_period_end
        else v_now
    end;
    v_new_end := v_base + make_interval(days => p_duration_days);

    -- Preserve active Family Pro tier if a Solo order is ever processed mid-term
    if v_sub.status = 'active'
       and v_sub.current_period_end > v_now
       and v_existing_is_family
       and not v_new_is_family then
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
-- 3. Explicit allow-list for create_shop_invite & join_shop_by_code
--    (active/grace Family Pro OR active Trial only)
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

    if not exists (
        select 1 from public.shop_subscriptions
        where shop_id = p_shop_id
          and (
              (
                  plan_code in ('monthly_199', 'annual_1999')
                  and (
                      (status = 'active' and current_period_end > now())
                      or (grace_until is not null and grace_until > now())
                  )
              )
              or (status = 'trial' and trial_ends_at > now())
          )
    ) then
        raise exception 'Active Family Pro or Trial subscription is required to invite family or staff members.';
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

    -- Serialize with delete_user_account_data's FOR UPDATE lock on shops
    select * into v_shop
    from public.shops
    where id = v_invite.shop_id
    for share;

    if not found then
        raise exception 'Invite code is invalid, expired, used, or revoked';
    end if;

    -- Do not burn invite code if caller is already a member of this shop
    if exists (
        select 1 from public.shop_members
        where shop_id = v_invite.shop_id and user_id = v_uid
    ) then
        return v_shop;
    end if;

    if not exists (
        select 1 from public.shop_subscriptions
        where shop_id = v_invite.shop_id
          and (
              (
                  plan_code in ('monthly_199', 'annual_1999')
                  and (
                      (status = 'active' and current_period_end > now())
                      or (grace_until is not null and grace_until > now())
                  )
              )
              or (status = 'trial' and trial_ends_at > now())
          )
    ) then
        raise exception 'This shop requires an active Family Pro or Trial subscription to add members.';
    end if;

    insert into public.shop_members (shop_id, user_id, role, display_name, phone)
    values (v_invite.shop_id, v_uid, 'staff', coalesce(nullif(trim(p_display_name), ''), 'Family member'), trim(p_phone))
    on conflict (shop_id, user_id) do nothing;

    update public.shop_invites
    set used_by = coalesce(used_by, v_uid),
        used_at = coalesce(used_at, now())
    where code = v_invite.code;

    return v_shop;
end;
$$;

revoke execute on function public.create_shop_invite(uuid, integer) from public, anon;
grant execute on function public.create_shop_invite(uuid, integer) to authenticated;
revoke execute on function public.join_shop_by_code(text, text, text) from public, anon;
grant execute on function public.join_shop_by_code(text, text, text) to authenticated;

-- ============================================================================
-- 4. BEFORE UPDATE triggers on public.shops & public.products
--    (Customers remain member-writable for legitimate Udhaar billing/collection)
-- ============================================================================
create or replace function public.guard_shops_immutable_fields()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if auth.uid() is null then
        return new;
    end if;

    if new.id is distinct from old.id
       or new.created_by is distinct from old.created_by
       or new.created_at is distinct from old.created_at then
        raise exception 'Shop id, created_by, and created_at cannot be modified';
    end if;

    return new;
end;
$$;

drop trigger if exists trg_guard_shops_immutable_fields on public.shops;
create trigger trg_guard_shops_immutable_fields
    before update on public.shops
    for each row execute function public.guard_shops_immutable_fields();

create or replace function public.guard_staff_products_update()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
    if auth.uid() is null or public.is_shop_owner(old.shop_id) then
        return new;
    end if;

    if new.selling_price_paise is distinct from old.selling_price_paise
       or new.unit_cost_paise is distinct from old.unit_cost_paise
       or new.mrp_paise is distinct from old.mrp_paise
       or new.archived is distinct from old.archived then
        raise exception 'Only shop owners can modify product prices or archive status';
    end if;

    return new;
end;
$$;

drop trigger if exists trg_guard_staff_products_update on public.products;
create trigger trg_guard_staff_products_update
    before update on public.products
    for each row execute function public.guard_staff_products_update();

-- ============================================================================
-- 5. Atomic account-data deletion RPC (service_role only)
--    Locks affected shops FOR UPDATE to prevent join_shop_by_code races.
-- ============================================================================
create or replace function public.delete_user_account_data(p_user_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_shop_ids uuid[];
    v_shop_id uuid;
    v_next_owner_id uuid;
    v_has_owner boolean;
    v_deleted_shop_ids uuid[] := '{}';
begin
    if p_user_id is null then
        raise exception 'p_user_id is required';
    end if;

    -- Collect and deterministically lock every shop the user belongs to or created.
    select coalesce(array_agg(s.id order by s.id), '{}')
    into v_shop_ids
    from (
        select s.id
        from public.shops s
        where s.created_by = p_user_id
           or exists (
               select 1 from public.shop_members sm
               where sm.shop_id = s.id and sm.user_id = p_user_id
           )
        order by s.id
        for update of s
    ) s;

    -- Remove user's memberships.
    delete from public.shop_members
    where user_id = p_user_id;

    -- Clear non-cascading used_by references on shop_invites.
    update public.shop_invites
    set used_by = null
    where used_by = p_user_id;

    -- For each locked shop: delete if empty, else transfer ownership to an existing owner
    -- or the earliest-joined remaining member.
    foreach v_shop_id in array v_shop_ids loop
        select sm.user_id, (sm.role = 'owner')
        into v_next_owner_id, v_has_owner
        from public.shop_members sm
        where sm.shop_id = v_shop_id
        order by
            case when sm.role = 'owner' then 0 else 1 end asc,
            sm.joined_at asc
        limit 1;

        if not found then
            delete from public.shops where id = v_shop_id;
            v_deleted_shop_ids := array_append(v_deleted_shop_ids, v_shop_id);
        else
            if not v_has_owner then
                update public.shop_members
                set role = 'owner'
                where shop_id = v_shop_id
                  and user_id = v_next_owner_id;
            end if;

            update public.shop_invites
            set created_by = v_next_owner_id
            where shop_id = v_shop_id
              and created_by = p_user_id;

            update public.shops
            set created_by = v_next_owner_id
            where id = v_shop_id
              and created_by = p_user_id;
        end if;
    end loop;

    -- Clean up any remaining orphaned invites created by this user.
    delete from public.shop_invites
    where created_by = p_user_id;

    return jsonb_build_object('deleted_shop_ids', to_jsonb(v_deleted_shop_ids));
end;
$$;

revoke execute on function public.delete_user_account_data(uuid) from public, anon, authenticated;
grant execute on function public.delete_user_account_data(uuid) to service_role;

-- ============================================================================
-- 6. Global 1-hour pruning in check_and_record_checkout_rate_limit
-- ============================================================================
create or replace function public.check_and_record_checkout_rate_limit(
    p_user_id uuid,
    p_shop_id uuid,
    p_max_requests integer default 6,
    p_window_seconds integer default 600
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    v_recent_count integer;
begin
    -- Serialize concurrent checks per user
    perform pg_advisory_xact_lock(hashtext('checkout_rl_' || p_user_id::text));

    -- Opportunistic global cleanup of rows older than 1 hour
    delete from public.checkout_rate_limits
    where created_at < now() - interval '1 hour';

    select count(*) into v_recent_count
    from public.checkout_rate_limits
    where user_id = p_user_id
      and created_at >= now() - make_interval(secs => p_window_seconds);

    if v_recent_count >= p_max_requests then
        return false;
    end if;

    insert into public.checkout_rate_limits (user_id, shop_id)
    values (p_user_id, p_shop_id);

    return true;
end;
$$;

revoke execute on function public.check_and_record_checkout_rate_limit(uuid, uuid, integer, integer)
    from public, anon, authenticated;
grant execute on function public.check_and_record_checkout_rate_limit(uuid, uuid, integer, integer)
    to service_role;

-- ============================================================================
-- 7. Namespace advisory lock key in create_shop_and_join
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

    -- Serialize concurrent shop creation calls for the same user (namespaced lock)
    perform pg_advisory_xact_lock(hashtext('create_shop_' || v_uid::text));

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
-- 8. Drop catch-22 shop_owners_insert_own_shops policy on public.shops
-- ============================================================================
drop policy if exists "shop_owners_insert_own_shops" on public.shops;
