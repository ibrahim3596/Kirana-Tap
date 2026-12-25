import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const FN_NAME = "create-razorpay-subscription";

const PLAN_CATALOG: Record<string, { amountPaise: number; durationDays: number; label: string; tier: "solo" | "family" }> = {
  solo_monthly_99: { amountPaise: 9900, durationDays: 30, label: "Solo Pro (30 Days)", tier: "solo" },
  solo_annual_999: { amountPaise: 99900, durationDays: 365, label: "Solo Pro (1 Year)", tier: "solo" },
  monthly_199: { amountPaise: 19900, durationDays: 30, label: "Family Pro (30 Days)", tier: "family" },
  annual_1999: { amountPaise: 199900, durationDays: 365, label: "Family Pro (1 Year)", tier: "family" },
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  const startedAt = Date.now();
  const requestId = crypto.randomUUID().slice(0, 8);

  if (req.method !== "POST") {
    return respond({ error: "Method not allowed" }, 405, { requestId, startedAt, event: "method_not_allowed" });
  }

  try {
    const authHeader = req.headers.get("Authorization") ?? "";
    if (!authHeader.startsWith("Bearer ")) {
      return respond({ error: "Missing Bearer token" }, 401, { requestId, startedAt, event: "missing_bearer" });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const rzpKeyId = Deno.env.get("RAZORPAY_KEY_ID") ?? "";
    const rzpKeySecret = Deno.env.get("RAZORPAY_KEY_SECRET") ?? "";

    if (!supabaseUrl || !supabaseAnonKey || !serviceRoleKey || !rzpKeyId || !rzpKeySecret) {
      return respond({ error: "Server billing configuration incomplete" }, 500, {
        requestId,
        startedAt,
        event: "config_incomplete",
      });
    }

    const userClient = createClient(supabaseUrl, supabaseAnonKey, {
      global: { headers: { Authorization: authHeader } },
    });
    const { data: userData, error: userErr } = await userClient.auth.getUser();
    if (userErr || !userData?.user) {
      return respond({ error: "Unauthorized" }, 401, { requestId, startedAt, event: "unauthorized" });
    }
    const userId = userData.user.id;

    let body: Record<string, unknown>;
    try {
      body = await req.json();
    } catch {
      return respond({ error: "Invalid JSON payload" }, 400, { requestId, startedAt, event: "invalid_json" });
    }
    const shopId = String(body?.shop_id ?? "").trim();
    const planCode = String(body?.plan_code ?? "").trim();
    const plan = PLAN_CATALOG[planCode];
    if (!UUID_REGEX.test(shopId) || !plan) {
      return respond({ error: "Invalid shop_id or plan_code" }, 400, {
        requestId,
        startedAt,
        shopId,
        planCode,
        event: "invalid_params",
      });
    }

    const { data: isOwner, error: ownerErr } = await userClient.rpc("is_shop_owner", {
      p_shop_id: shopId,
    });
    if (ownerErr || !isOwner) {
      return respond({ error: "Only the shop owner can manage subscriptions" }, 403, {
        requestId,
        startedAt,
        shopId,
        planCode,
        event: "not_owner",
      });
    }

    // Prevent accidental Solo Pro purchase while an active Family Pro pass still has remaining days.
    // Checked before the rate limiter so blocked Solo attempts do not burn quota.
    if (plan.tier === "solo") {
      const { data: existingSub, error: subErr } = await userClient
        .from("shop_subscriptions")
        .select("plan_code, status, current_period_end")
        .eq("shop_id", shopId)
        .maybeSingle();

      if (subErr) {
        return respond({ error: "Unable to verify current subscription tier" }, 500, {
          requestId,
          startedAt,
          shopId,
          planCode,
          event: "tier_check_failed",
        });
      }

      const existingPlan = PLAN_CATALOG[String(existingSub?.plan_code ?? "")];
      const periodEndMs = existingSub?.current_period_end ? Date.parse(existingSub.current_period_end) : 0;
      if (
        existingSub?.status === "active" &&
        existingPlan?.tier === "family" &&
        Number.isFinite(periodEndMs) &&
        periodEndMs > Date.now()
      ) {
        return respond(
          {
            error:
              "This shop has an active Family Pro pass. Renew Family Pro now or wait until it expires to switch to Solo Pro.",
          },
          409,
          { requestId, startedAt, shopId, planCode, event: "blocked_family_downgrade" },
        );
      }
    }

    // Rate limit: max 6 checkout orders per 10 minutes per user (fail-closed on RPC error).
    const admin = createClient(supabaseUrl, serviceRoleKey);
    const { data: allowed, error: rlErr } = await admin.rpc("check_and_record_checkout_rate_limit", {
      p_user_id: userId,
      p_shop_id: shopId,
      p_max_requests: 6,
      p_window_seconds: 600,
    });
    if (rlErr) {
      return respond(
        { error: "Billing rate limiter temporarily unavailable. Please try again shortly." },
        503,
        { requestId, startedAt, shopId, planCode, event: "rate_limit_check_error", extra: { detail: rlErr.message } },
      );
    }
    if (allowed === false) {
      return respond(
        { error: "Too many checkout attempts. Please wait a few minutes and try again." },
        429,
        { requestId, startedAt, shopId, planCode, event: "rate_limited" },
      );
    }

    const epochSec = Math.floor(Date.now() / 1000);
    const receipt = `kt_${shopId.slice(0, 8)}_${epochSec}`;
    const basicAuth = btoa(`${rzpKeyId}:${rzpKeySecret}`);
    const rzpRes = await fetch("https://api.razorpay.com/v1/orders", {
      method: "POST",
      headers: {
        Authorization: `Basic ${basicAuth}`,
        "Content-Type": "application/json",
      },
      signal: AbortSignal.timeout(10_000),
      body: JSON.stringify({
        amount: plan.amountPaise,
        currency: "INR",
        receipt,
        notes: {
          shop_id: shopId,
          plan_code: planCode,
        },
      }),
    });

    const order = await rzpRes.json();
    if (!rzpRes.ok || !order?.id) {
      return respond({ error: "Razorpay order creation failed" }, 502, {
        requestId,
        startedAt,
        shopId,
        planCode,
        event: "razorpay_order_failed",
        extra: { rzp_status: rzpRes.status, rzp_code: order?.error?.code ?? "" },
      });
    }

    return respond(
      {
        order_id: String(order.id),
        amount_paise: plan.amountPaise,
        currency: "INR",
        plan_code: planCode,
        key_id: rzpKeyId,
        subscription_id: "",
        short_url: "",
      },
      200,
      { requestId, startedAt, shopId, planCode, event: "order_created", extra: { order_id: String(order.id) } },
    );
  } catch (err) {
    return respond({ error: "Unexpected error" }, 500, {
      requestId,
      startedAt,
      event: "unexpected_error",
      extra: { message: err instanceof Error ? err.message : String(err) },
    });
  }
});

function log(level: "info" | "warn" | "error", fields: Record<string, unknown>) {
  const line = JSON.stringify({ level, fn: FN_NAME, ts: new Date().toISOString(), ...fields });
  if (level === "error") console.error(line);
  else if (level === "warn") console.warn(line);
  else console.log(line);
}

function respond(
  data: unknown,
  status: number,
  meta: {
    requestId: string;
    startedAt: number;
    event: string;
    shopId?: string;
    planCode?: string;
    extra?: Record<string, unknown>;
  },
): Response {
  const level = status >= 500 ? "error" : status >= 400 ? "warn" : "info";
  log(level, {
    request_id: meta.requestId,
    event: meta.event,
    status,
    duration_ms: Date.now() - meta.startedAt,
    ...(meta.shopId ? { shop_id: meta.shopId } : {}),
    ...(meta.planCode ? { plan_code: meta.planCode } : {}),
    ...(meta.extra ?? {}),
  });
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
