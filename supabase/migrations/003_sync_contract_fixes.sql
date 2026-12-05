-- 003_sync_contract_fixes.sql
-- Aligns Supabase schema & RLS with RetailApp Kotlin DTOs and multi-device sync.

-- 1. Missing columns on products
alter table public.products
    add column if not exists archived boolean not null default false,
    add column if not exists sku text not null default '',
    add column if not exists mrp_paise bigint not null default 0,
    add column if not exists is_loose boolean not null default false,
    add column if not exists barcode text not null default '';

-- 2. Missing columns on sale_bills and sale_bill_lines
alter table public.sale_bills
    add column if not exists is_credit_paid boolean not null default false,
    add column if not exists client_checkout_token text;

alter table public.sale_bill_lines
    add column if not exists created_at_ms bigint not null default (extract(epoch from now()) * 1000)::bigint;

create index if not exists idx_sale_bill_lines_shop_created
    on public.sale_bill_lines (shop_id, created_at_ms);

-- 3. Missing columns on returns
alter table public.returns
    add column if not exists product_id text not null default '',
    add column if not exists product_name text not null default '',
    add column if not exists quantity double precision not null default 0,
    add column if not exists unit text not null default 'pc',
    add column if not exists reason text not null default '',
    add column if not exists refund_method text not null default 'Cash';

-- 4. Allow shop members to upsert their own shop row (needed by initial snapshot backfill)
drop policy if exists "shop_members_insert_own_shops" on public.shops;
create policy "shop_members_insert_own_shops"
    on public.shops for insert
    with check (
        exists (
            select 1 from public.shop_members sm
            where sm.shop_id = id and sm.user_id = auth.uid()
        )
    );
