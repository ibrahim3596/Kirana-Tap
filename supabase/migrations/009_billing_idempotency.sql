-- 009_billing_idempotency.sql
-- Atomic payment idempotency ledger so concurrent verify-razorpay-subscription
-- and razorpay-webhook invocations can never double-stack prepaid pass days.

create table if not exists public.applied_razorpay_payments (
  payment_id text primary key,
  order_id text,
  shop_id uuid not null references public.shops(id) on delete cascade,
  plan_code text not null check (
    plan_code in ('solo_monthly_99', 'solo_annual_999', 'monthly_199', 'annual_1999')
  ),
  amount_paise integer not null check (amount_paise > 0),
  source text not null default 'verify' check (source in ('verify', 'webhook')),
  applied_at timestamptz not null default now()
);

create index if not exists idx_applied_razorpay_payments_shop_id
  on public.applied_razorpay_payments(shop_id);

-- Lock down to service_role only (Edge Functions use service_role key).
alter table public.applied_razorpay_payments enable row level security;

-- Backfill any existing last_payment_id rows from shop_subscriptions so
-- replays of previously verified payments are also rejected atomically.
insert into public.applied_razorpay_payments (
  payment_id,
  shop_id,
  plan_code,
  amount_paise,
  source,
  applied_at
)
select
  s.last_payment_id,
  s.shop_id,
  s.plan_code,
  case s.plan_code
    when 'solo_monthly_99' then 9900
    when 'solo_annual_999' then 99900
    when 'monthly_199' then 19900
    when 'annual_1999' then 199900
    else 19900
  end,
  'verify',
  coalesce(s.updated_at, now())
from public.shop_subscriptions s
where s.last_payment_id is not null
  and length(trim(s.last_payment_id)) > 0
  and s.plan_code in ('solo_monthly_99', 'solo_annual_999', 'monthly_199', 'annual_1999')
on conflict (payment_id) do nothing;
