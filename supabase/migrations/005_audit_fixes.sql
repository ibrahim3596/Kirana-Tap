-- 005_audit_fixes.sql
-- Batch 1 security & sync audit fixes:
-- 1) Ensure create_shop_and_join assigns role = 'owner' and backfill existing creators
-- 2) Replace missed permissive 001/003 RLS policies with role-scoped policies
-- 3) Harden create_shop_invite, join_shop_by_code, revoke_shop_invite & SECURITY DEFINER grants
-- 4) Add razorpay_webhook_events table & last_webhook_created_at column for idempotent, ordered webhooks

-- 1. Fix create_shop_and_join owner role + re-run owner backfill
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
    v_shop public.shops;
begin
    if v_uid is null then
        raise exception 'Authentication required';
    end if;

    insert into public.shops (name, phone, receipt_header, receipt_footer, created_by)
    values (trim(p_name), trim(p_phone), trim(p_header), trim(p_footer), v_uid)
    returning * into v_shop;

    insert into public.shop_members (shop_id, user_id, role, display_name, phone)
    values (v_shop.id, v_uid, 'owner', coalesce(nullif(trim(p_display_name), ''), 'Owner'), trim(p_phone))
    on conflict (shop_id, user_id) do nothing;

    return v_shop;
end;
$$;

update public.shop_members sm
set role = 'owner'
from public.shops s
where sm.shop_id = s.id
  and sm.user_id = s.created_by
  and sm.role <> 'owner';

-- 2. Drop missed permissive 001/003 policies and replace with role-scoped policies

-- public.shops
drop policy if exists "shop_members_update_own_shops" on public.shops;
drop policy if exists "shop_members_insert_own_shops" on public.shops;
drop policy if exists "shop_owners_update_shops" on public.shops;
create policy "shop_owners_update_shops"
    on public.shops for update
    using (public.is_shop_owner(id))
    with check (public.is_shop_owner(id));
drop policy if exists "shop_owners_insert_own_shops" on public.shops;
create policy "shop_owners_insert_own_shops"
    on public.shops for insert
    with check (public.is_shop_owner(id));

-- public.shop_invites
drop policy if exists "shop_invites_select_same_shop" on public.shop_invites;
drop policy if exists "shop_owners_manage_invites" on public.shop_invites;
create policy "shop_owners_manage_invites"
    on public.shop_invites for all
    using (public.is_shop_owner(shop_id))
    with check (public.is_shop_owner(shop_id));

-- public.sale_bills
drop policy if exists "sale_bills_member_all" on public.sale_bills;
drop policy if exists "sale_bills_member_select" on public.sale_bills;
create policy "sale_bills_member_select"
    on public.sale_bills for select
    using (public.is_shop_member(shop_id));
drop policy if exists "sale_bills_member_insert" on public.sale_bills;
create policy "sale_bills_member_insert"
    on public.sale_bills for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "sale_bills_member_update" on public.sale_bills;
create policy "sale_bills_member_update"
    on public.sale_bills for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_sale_bills" on public.sale_bills;
create policy "shop_owners_delete_sale_bills"
    on public.sale_bills for delete
    using (public.is_shop_owner(shop_id));

-- public.returns
drop policy if exists "returns_member_all" on public.returns;
drop policy if exists "returns_member_select" on public.returns;
create policy "returns_member_select"
    on public.returns for select
    using (public.is_shop_member(shop_id));
drop policy if exists "returns_member_insert" on public.returns;
create policy "returns_member_insert"
    on public.returns for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "returns_member_update" on public.returns;
create policy "returns_member_update"
    on public.returns for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_returns" on public.returns;
create policy "shop_owners_delete_returns"
    on public.returns for delete
    using (public.is_shop_owner(shop_id));

-- public.expenses
drop policy if exists "expenses_member_all" on public.expenses;
drop policy if exists "expenses_member_select" on public.expenses;
create policy "expenses_member_select"
    on public.expenses for select
    using (public.is_shop_member(shop_id));
drop policy if exists "expenses_member_insert" on public.expenses;
create policy "expenses_member_insert"
    on public.expenses for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "expenses_member_update" on public.expenses;
create policy "expenses_member_update"
    on public.expenses for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_expenses" on public.expenses;
create policy "shop_owners_delete_expenses"
    on public.expenses for delete
    using (public.is_shop_owner(shop_id));

-- public.customer_ledger_entries
drop policy if exists "customer_ledger_member_all" on public.customer_ledger_entries;
drop policy if exists "customer_ledger_member_select" on public.customer_ledger_entries;
create policy "customer_ledger_member_select"
    on public.customer_ledger_entries for select
    using (public.is_shop_member(shop_id));
drop policy if exists "customer_ledger_member_insert" on public.customer_ledger_entries;
create policy "customer_ledger_member_insert"
    on public.customer_ledger_entries for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "customer_ledger_member_update" on public.customer_ledger_entries;
create policy "customer_ledger_member_update"
    on public.customer_ledger_entries for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_ledger" on public.customer_ledger_entries;
create policy "shop_owners_delete_ledger"
    on public.customer_ledger_entries for delete
    using (public.is_shop_owner(shop_id));

-- public.sale_bill_lines
drop policy if exists "sale_bill_lines_member_all" on public.sale_bill_lines;
drop policy if exists "sale_bill_lines_member_select" on public.sale_bill_lines;
create policy "sale_bill_lines_member_select"
    on public.sale_bill_lines for select
    using (public.is_shop_member(shop_id));
drop policy if exists "sale_bill_lines_member_insert" on public.sale_bill_lines;
create policy "sale_bill_lines_member_insert"
    on public.sale_bill_lines for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "sale_bill_lines_member_update" on public.sale_bill_lines;
create policy "sale_bill_lines_member_update"
    on public.sale_bill_lines for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_sale_bill_lines" on public.sale_bill_lines;
create policy "shop_owners_delete_sale_bill_lines"
    on public.sale_bill_lines for delete
    using (public.is_shop_owner(shop_id));

-- public.stock_movements
drop policy if exists "stock_movements_member_all" on public.stock_movements;
drop policy if exists "stock_movements_member_select" on public.stock_movements;
create policy "stock_movements_member_select"
    on public.stock_movements for select
    using (public.is_shop_member(shop_id));
drop policy if exists "stock_movements_member_insert" on public.stock_movements;
create policy "stock_movements_member_insert"
    on public.stock_movements for insert
    with check (public.is_shop_member(shop_id));
drop policy if exists "stock_movements_member_update" on public.stock_movements;
create policy "stock_movements_member_update"
    on public.stock_movements for update
    using (public.is_shop_member(shop_id))
    with check (public.is_shop_member(shop_id));
drop policy if exists "shop_owners_delete_stock_movements" on public.stock_movements;
create policy "shop_owners_delete_stock_movements"
    on public.stock_movements for delete
    using (public.is_shop_owner(shop_id));

-- 3. Harden invite RPCs & SECURITY DEFINER grants
drop function if exists public.create_shop_invite(uuid, integer);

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

create or replace function public.revoke_shop_invite(p_code text)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_shop_id uuid;
begin
    select shop_id into v_shop_id from public.shop_invites where code = upper(trim(p_code));
    if v_uid is null or v_shop_id is null or not public.is_shop_owner(v_shop_id) then
        raise exception 'Not authorized to revoke invite';
    end if;

    update public.shop_invites
    set revoked_at = now()
    where code = upper(trim(p_code));
end;
$$;

revoke execute on function public.is_shop_member(uuid) from public, anon;
grant execute on function public.is_shop_member(uuid) to authenticated;

revoke execute on function public.is_shop_owner(uuid) from public, anon;
grant execute on function public.is_shop_owner(uuid) to authenticated;

revoke execute on function public.create_shop_and_join(text, text, text, text, text) from public, anon;
grant execute on function public.create_shop_and_join(text, text, text, text, text) to authenticated;

revoke execute on function public.create_shop_invite(uuid, integer) from public, anon;
grant execute on function public.create_shop_invite(uuid, integer) to authenticated;

revoke execute on function public.join_shop_by_code(text, text, text) from public, anon;
grant execute on function public.join_shop_by_code(text, text, text) to authenticated;

revoke execute on function public.revoke_shop_invite(text) from public, anon;
grant execute on function public.revoke_shop_invite(text) to authenticated;

-- 4. Webhook idempotency & ordering support
create table if not exists public.razorpay_webhook_events (
    event_id text primary key,
    shop_id uuid not null references public.shops(id) on delete cascade,
    event_type text not null,
    event_created_at timestamptz,
    received_at timestamptz not null default now()
);

alter table public.razorpay_webhook_events enable row level security;

alter table public.shop_subscriptions
    add column if not exists last_webhook_created_at timestamptz;
