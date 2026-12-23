-- 006_sync_and_billing_hardening.sql
-- Batch 1 sync & billing hardening:
-- 1) Default shops.created_by to auth.uid() so Android POST /rest/v1/shops?on_conflict=id works without PATCH
-- 2) Insert initial 15-day trial row in shop_subscriptions inside create_shop_and_join and backfill existing shops
-- 3) Add updated_at_ms + index to sale_bills and sale_bill_lines for cross-device sync of updates

-- 1. Default shops.created_by to auth.uid()
alter table public.shops
    alter column created_by set default auth.uid();

-- 2. Initial trial row on shop creation (prevents infinite trial reset loophole)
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

    insert into public.shop_subscriptions (shop_id, plan_code, status, trial_ends_at)
    values (v_shop.id, 'trial', 'trial', now() + interval '15 days')
    on conflict (shop_id) do nothing;

    return v_shop;
end;
$$;

revoke execute on function public.create_shop_and_join(text, text, text, text, text) from public, anon;
grant execute on function public.create_shop_and_join(text, text, text, text, text) to authenticated;

-- Backfill any existing shops missing a shop_subscriptions row
insert into public.shop_subscriptions (shop_id, plan_code, status, trial_ends_at)
select s.id, 'trial', 'trial', s.created_at + interval '15 days'
from public.shops s
where not exists (
    select 1
    from public.shop_subscriptions sub
    where sub.shop_id = s.id
)
on conflict (shop_id) do nothing;

-- 3. Add updated_at_ms to sale_bills and sale_bill_lines
alter table public.sale_bills
    add column if not exists updated_at_ms bigint;

update public.sale_bills
set updated_at_ms = created_at_ms
where updated_at_ms is null or updated_at_ms = 0;

alter table public.sale_bills
    alter column updated_at_ms set not null,
    alter column updated_at_ms set default (extract(epoch from now()) * 1000)::bigint;

create index if not exists idx_sale_bills_shop_updated
    on public.sale_bills (shop_id, updated_at_ms);

alter table public.sale_bill_lines
    add column if not exists updated_at_ms bigint;

update public.sale_bill_lines
set updated_at_ms = created_at_ms
where updated_at_ms is null or updated_at_ms = 0;

alter table public.sale_bill_lines
    alter column updated_at_ms set not null,
    alter column updated_at_ms set default (extract(epoch from now()) * 1000)::bigint;

create index if not exists idx_sale_bill_lines_shop_updated
    on public.sale_bill_lines (shop_id, updated_at_ms);
