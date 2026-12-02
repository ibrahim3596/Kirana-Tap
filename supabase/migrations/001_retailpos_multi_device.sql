-- RetailPOS V3 Multi-Device Supabase Schema (Postgres + RLS + Append-Only Sync)
-- Equal-access family shop model with Phone/WhatsApp OTP & Google OAuth.

create extension if not exists pgcrypto;

-- 1. Shops & Equal-Access Family Membership
create table if not exists public.shops (
    id uuid primary key default gen_random_uuid(),
    name text not null,
    phone text not null default '',
    receipt_header text not null default '',
    receipt_footer text not null default '',
    created_by uuid not null references auth.users(id),
    created_at timestamptz not null default now(),
    updated_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create table if not exists public.shop_members (
    shop_id uuid not null references public.shops(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    display_name text not null default 'Family member',
    phone text not null default '',
    joined_at timestamptz not null default now(),
    primary key (shop_id, user_id)
);

create table if not exists public.shop_invites (
    code text primary key,
    shop_id uuid not null references public.shops(id) on delete cascade,
    created_by uuid not null references auth.users(id),
    expires_at timestamptz not null,
    revoked_at timestamptz,
    used_by uuid references auth.users(id),
    used_at timestamptz,
    created_at timestamptz not null default now()
);

-- 2. Catalog & Append-Only Inventory Movements
create table if not exists public.products (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    name text not null,
    brand text not null default '',
    variant text not null default '',
    category text not null default 'General',
    selling_price_paise bigint not null,
    unit_cost_paise bigint not null default 0,
    cost_known boolean not null default true,
    unit text not null default 'pcs',
    stock double precision not null default 0,
    low_stock_at double precision not null default 5,
    pending_setup boolean not null default false,
    sold_without_stock boolean not null default false,
    updated_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

create table if not exists public.product_barcodes (
    shop_id uuid not null references public.shops(id) on delete cascade,
    barcode text not null,
    product_id text not null,
    updated_at_ms bigint not null,
    primary key (shop_id, barcode)
);

-- Append-only stock movements: concurrent phones never clobber stock deltas.
create table if not exists public.stock_movements (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    product_id text not null,
    delta double precision not null,
    unit_cost_paise bigint not null default 0,
    reason text not null,
    ref_id text,
    created_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

-- 3. Customers & Append-Only Udhaar Ledger
create table if not exists public.customers (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    name text not null,
    phone text not null,
    balance_paise bigint not null default 0,
    last_activity text not null default 'Today',
    updated_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

-- Append-only Udhaar ledger entries: concurrent credit bills & payments merge cleanly.
create table if not exists public.customer_ledger_entries (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    customer_id text not null,
    delta_paise bigint not null,
    kind text not null,
    ref_id text,
    note text not null default '',
    created_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

-- 4. Bills, Lines, Returns & Expenses
create table if not exists public.sale_bills (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    number text not null,
    date_label text not null,
    time_label text not null,
    method text not null,
    customer_id text,
    discount_paise bigint not null default 0,
    total_paise bigint not null,
    profit_paise bigint not null default 0,
    created_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

create table if not exists public.sale_bill_lines (
    shop_id uuid not null references public.shops(id) on delete cascade,
    bill_id text not null,
    line_index integer not null,
    product_id text not null,
    name text not null,
    quantity double precision not null,
    unit text not null,
    unit_price_paise bigint not null,
    unit_cost_paise bigint not null,
    cost_known boolean not null default true,
    primary key (shop_id, bill_id, line_index)
);

create table if not exists public.returns (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    bill_id text not null,
    bill_number text not null,
    date_label text not null,
    time_label text not null,
    refund_paise bigint not null,
    profit_reversal_paise bigint not null default 0,
    created_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

create table if not exists public.expenses (
    shop_id uuid not null references public.shops(id) on delete cascade,
    id text not null,
    title text not null,
    category text not null,
    amount_paise bigint not null,
    date_label text not null,
    note text not null default '',
    created_at_ms bigint not null,
    device_id text not null default '',
    primary key (shop_id, id)
);

create index if not exists idx_stock_movements_shop_time on public.stock_movements (shop_id, created_at_ms);
create index if not exists idx_ledger_entries_shop_time on public.customer_ledger_entries (shop_id, created_at_ms);
create index if not exists idx_sale_bills_shop_time on public.sale_bills (shop_id, created_at_ms);

-- 5. Membership Helper & Row-Level Security (Equal Access for All Shop Members)
create or replace function public.is_shop_member(target_shop_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (
        select 1
        from public.shop_members
        where shop_id = target_shop_id
          and user_id = auth.uid()
    );
$$;

alter table public.shops enable row level security;
alter table public.shop_members enable row level security;
alter table public.shop_invites enable row level security;
alter table public.products enable row level security;
alter table public.product_barcodes enable row level security;
alter table public.stock_movements enable row level security;
alter table public.customers enable row level security;
alter table public.customer_ledger_entries enable row level security;
alter table public.sale_bills enable row level security;
alter table public.sale_bill_lines enable row level security;
alter table public.returns enable row level security;
alter table public.expenses enable row level security;

create policy "shop_members_read_own_shops" on public.shops
    for select using (public.is_shop_member(id));
create policy "shop_members_update_own_shops" on public.shops
    for update using (public.is_shop_member(id));

create policy "shop_members_select_same_shop" on public.shop_members
    for select using (public.is_shop_member(shop_id));

create policy "shop_invites_select_same_shop" on public.shop_invites
    for select using (public.is_shop_member(shop_id));

create policy "products_member_all" on public.products
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "product_barcodes_member_all" on public.product_barcodes
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "stock_movements_member_all" on public.stock_movements
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "customers_member_all" on public.customers
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "customer_ledger_member_all" on public.customer_ledger_entries
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "sale_bills_member_all" on public.sale_bills
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "sale_bill_lines_member_all" on public.sale_bill_lines
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "returns_member_all" on public.returns
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));
create policy "expenses_member_all" on public.expenses
    for all using (public.is_shop_member(shop_id)) with check (public.is_shop_member(shop_id));

-- 6. RPCs: Create Shop, Generate 6-Char Family Invite, Join by Code, Revoke Invite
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

    insert into public.shop_members (shop_id, user_id, display_name, phone)
    values (v_shop.id, v_uid, coalesce(nullif(trim(p_display_name), ''), 'Owner'), trim(p_phone))
    on conflict do nothing;

    return v_shop;
end;
$$;

create or replace function public.create_shop_invite(
    p_shop_id uuid,
    p_ttl_hours integer default 24
)
returns public.shop_invites
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    v_code text := '';
    v_idx integer;
    v_invite public.shop_invites;
begin
    if v_uid is null or not public.is_shop_member(p_shop_id) then
        raise exception 'Not authorized for this shop';
    end if;

    for i in 1..6 loop
        v_idx := 1 + floor(random() * length(v_alphabet))::integer;
        v_code := v_code || substr(v_alphabet, v_idx, 1);
    end loop;

    insert into public.shop_invites (code, shop_id, created_by, expires_at)
    values (v_code, p_shop_id, v_uid, now() + make_interval(hours => greatest(1, p_ttl_hours)))
    returning * into v_invite;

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
      and expires_at > now()
    for update;

    if not found then
        raise exception 'Invite code is invalid, expired, or revoked';
    end if;

    insert into public.shop_members (shop_id, user_id, display_name, phone)
    values (v_invite.shop_id, v_uid, coalesce(nullif(trim(p_display_name), ''), 'Family member'), trim(p_phone))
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
    if v_uid is null or v_shop_id is null or not public.is_shop_member(v_shop_id) then
        raise exception 'Not authorized to revoke invite';
    end if;

    update public.shop_invites
    set revoked_at = now()
    where code = upper(trim(p_code));
end;
$$;
