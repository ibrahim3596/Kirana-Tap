-- 004_shop_subscriptions.sql
-- Subscription-only Razorpay SaaS entitlement table (₹199/mo or ₹1,999/yr).
-- Clients may SELECT their own shop's row; all writes are service_role Edge Functions only.

create table if not exists public.shop_subscriptions (
    shop_id uuid primary key references public.shops(id) on delete cascade,
    plan_code text not null default 'trial' check (plan_code in ('trial', 'monthly_199', 'annual_1999')),
    status text not null default 'trial' check (status in ('trial', 'created', 'active', 'pending', 'halted', 'cancelled', 'completed')),
    razorpay_subscription_id text unique,
    razorpay_customer_id text,
    current_period_end timestamptz,
    grace_until timestamptz,
    trial_ends_at timestamptz not null default (now() + interval '15 days'),
    last_webhook_event_id text,
    updated_at timestamptz not null default now()
);

create index if not exists idx_shop_subscriptions_razorpay_sub_id
    on public.shop_subscriptions (razorpay_subscription_id);

alter table public.shop_subscriptions enable row level security;

drop policy if exists "shop_members_read_own_subscription" on public.shop_subscriptions;
create policy "shop_members_read_own_subscription"
    on public.shop_subscriptions
    for select
    to authenticated
    using (public.is_shop_member(shop_id));
