# RetailPOS Supabase Edge Functions (Subscription-Only Razorpay)

Razorpay is used strictly for RetailPOS SaaS subscriptions (`₹199/month` or `₹1,999/year`). No Razorpay secrets are stored in the Android app.

## Required Edge Function Secrets

Set these in Supabase Dashboard → Edge Functions → Secrets (or via `supabase secrets set`):

- `RAZORPAY_KEY_ID`
- `RAZORPAY_KEY_SECRET`
- `RAZORPAY_PLAN_MONTHLY_199`
- `RAZORPAY_PLAN_ANNUAL_1999`
- `RAZORPAY_WEBHOOK_SECRET`
- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `SUPABASE_SERVICE_ROLE_KEY`

## Deploy

```bash
supabase functions deploy create-razorpay-subscription
supabase functions deploy razorpay-webhook --no-verify-jwt
```

## Razorpay Webhook Setup

Configure a Razorpay Webhook pointing to:

```text
https://<your-project-ref>.supabase.co/functions/v1/razorpay-webhook
```

Subscribe to events:
- `subscription.activated`
- `subscription.charged`
- `subscription.pending`
- `subscription.halted`
- `subscription.cancelled`
- `subscription.completed`
