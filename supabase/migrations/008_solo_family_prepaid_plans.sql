-- 008_solo_family_prepaid_plans.sql
-- Subscriptions v2: Prepaid One-Time UPI Packs (Solo Pro + Family Pro, No AutoPay via Razorpay Orders).
-- Preserves monthly_199 and annual_1999 as Family Pro codes for backward compatibility with existing shops.

alter table public.shop_subscriptions
    drop constraint if exists shop_subscriptions_plan_code_check;

alter table public.shop_subscriptions
    add constraint shop_subscriptions_plan_code_check
    check (plan_code in ('trial', 'solo_monthly_99', 'solo_annual_999', 'monthly_199', 'annual_1999'));

alter table public.shop_subscriptions
    add column if not exists last_payment_id text;
