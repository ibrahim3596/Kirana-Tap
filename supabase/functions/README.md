# RetailPOS Supabase Edge Functions (Prepaid Razorpay Passes)

Razorpay is used strictly for RetailPOS SaaS prepaid passes:
- **Solo Pro**: `₹99` (30 days, `solo_monthly_99`) or `₹999` (1 year, `solo_annual_999`) — single-device owner access.
- **Family Pro**: `₹199` (30 days, `monthly_199`) or `₹1,999` (1 year, `annual_1999`) — multi-device owner + invited family/staff access.

No Razorpay secrets are stored in the Android app.

## Required Edge Function Secrets

Set these in Supabase Dashboard → Edge Functions → Secrets (or via `supabase secrets set`):

- `RAZORPAY_KEY_ID`
- `RAZORPAY_KEY_SECRET`
- `RAZORPAY_WEBHOOK_SECRET`

Provided automatically by the Supabase Edge Functions runtime:

- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `SUPABASE_SERVICE_ROLE_KEY`

## Deploy

```bash
supabase functions deploy create-razorpay-subscription
supabase functions deploy verify-razorpay-subscription
supabase functions deploy razorpay-webhook --no-verify-jwt
supabase functions deploy delete-account
```

## Razorpay Webhook Setup

Configure a Razorpay Webhook pointing to:

```text
https://<your-project-ref>.supabase.co/functions/v1/razorpay-webhook
```

Required webhook events for prepaid passes:
- `order.paid`
- `payment.captured`

*(Legacy `subscription.*` events remain handled only for backwards compatibility with any pre-existing recurring subscriptions.)*
