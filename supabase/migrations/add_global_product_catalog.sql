-- add_global_product_catalog.sql
-- Defines public.global_product_catalog matching retailpos_catalog_master.csv for Supabase COPY import.

create table if not exists public.global_product_catalog (
    id bigserial primary key,
    barcode text,
    barcode_verified boolean not null default false,
    product_name text not null,
    brand text,
    category text not null,
    sub_category text,
    item_type text not null,
    pack_size text,
    billing_unit text not null,
    quick_qty_presets text not null,
    mrp_rupees numeric(12, 2),
    mrp_paise bigint,
    selling_price_rupees numeric(12, 2),
    selling_price_paise bigint,
    estimated_purchase_cost_paise bigint,
    is_cost_estimated boolean not null default false,
    gst_slab_pct integer not null default 12,
    hsn_code text,
    search_aliases_en_hi text,
    source text not null
);

create index if not exists idx_global_product_catalog_barcode
    on public.global_product_catalog (barcode)
    where barcode is not null and barcode <> '';

create index if not exists idx_global_product_catalog_category
    on public.global_product_catalog (category);
