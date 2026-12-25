import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const GRACE_MS = 7 * 24 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ORDER_ID_REGEX = /^order_[A-Za-z0-9]+$/;
const PAYMENT_ID_REGEX = /^pay_[A-Za-z0-9]+$/;
const SIGNATURE_REGEX = /^[0-9a-f]{64}$/;
const SUB_ID_REGEX = /^sub_[A-Za-z0-9]+$/;

const PLAN_CATALOG: Record<string, { amountPaise: number; durationDays: number; tier: "solo" | "family" }> = {
  solo_monthly_99: { amountPaise: 9900, durationDays: 30, tier: "solo" },
  solo_annual_999: { amountPaise: 99900, durationDays: 365, tier: "solo" },
  monthly_199: { amountPaise: 19900, durationDays: 30, tier: "family" },
  annual_1999: { amountPaise: 199900, durationDays: 365, tier: "family" },
};

Deno.serve(async (req: Request) => {
  const __startedAt = Date.now();
  const __reqId = crypto.randomUUID().slice(0, 8);
  const __res = await (async (): Promise<Response> => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return json({ error: "Method not allowed" }, 405);
  }

  try {
    const authHeader = req.headers.get("Authorization") ?? "";
    if (!authHeader.startsWith("Bearer ")) {
      return json({ error: "Missing Bearer token" }, 401);
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const rzpKeyId = Deno.env.get("RAZORPAY_KEY_ID") ?? "";
    const rzpKeySecret = Deno.env.get("RAZORPAY_KEY_SECRET") ?? "";

    if (!supabaseUrl || !supabaseAnonKey || !serviceRoleKey || !rzpKeyId || !rzpKeySecret) {
      return json({ error: "Server billing configuration incomplete" }, 500);
    }

    const userClient = createClient(supabaseUrl, supabaseAnonKey, {
      global: { headers: { Authorization: authHeader } },
    });
    const { data: userData, error: userErr } = await userClient.auth.getUser();
    if (userErr || !userData?.user) {
      return json({ error: "Unauthorized" }, 401);
    }

    let body: Record<string, unknown>;
    try {
      body = await req.json();
    } catch {
      return json({ error: "Invalid JSON payload" }, 400);
    }

    const shopId = String(body?.shop_id ?? "").trim();
    if (!UUID_REGEX.test(shopId)) {
      return json({ error: "Invalid shop_id" }, 400);
    }

    const { data: isOwner, error: ownerErr } = await userClient.rpc("is_shop_owner", {
      p_shop_id: shopId,
    });
    if (ownerErr || !isOwner) {
      return json({ error: "Only the shop owner can verify subscriptions" }, 403);
    }

    const userId = userData.user.id;
    const admin = createClient(supabaseUrl, serviceRoleKey);

    // Rate limit per user (fail-closed on RPC error).
    const { data: allowed, error: rlErr } = await admin.rpc("check_and_record_checkout_rate_limit", {
      p_user_id: userId,
      p_shop_id: shopId,
      p_max_requests: 6,
      p_window_seconds: 600,
    });
    if (rlErr) {
      console.error("Rate limit check error", rlErr.message);
      return json({ error: "Billing rate limiter temporarily unavailable. Please try again shortly." }, 503);
    }
    if (allowed === false) {
      return json({ error: "Too many verification attempts. Please wait a few minutes and try again." }, 429);
    }

    const orderId = String(body?.order_id ?? "").trim();
    const paymentId = String(body?.payment_id ?? "").trim();
    const signature = String(body?.signature ?? "").trim().toLowerCase();
    const basicAuth = btoa(`${rzpKeyId}:${rzpKeySecret}`);

    // --- Path A: Prepaid One-Time Razorpay Order (Subscriptions v2) ---
    if (orderId) {
      if (!ORDER_ID_REGEX.test(orderId) || !PAYMENT_ID_REGEX.test(paymentId) || !SIGNATURE_REGEX.test(signature)) {
        return json({ error: "Invalid order_id, payment_id, or signature format" }, 400);
      }

      const signedPayload = `${orderId}|${paymentId}`;
      const validSig = await verifyHmacSha256(rzpKeySecret, signedPayload, signature);
      if (!validSig) {
        return json({ error: "Invalid payment signature" }, 400);
      }

      const [orderRes, paymentRes] = await Promise.all([
        fetch(`https://api.razorpay.com/v1/orders/${encodeURIComponent(orderId)}`, {
          method: "GET",
          headers: { Authorization: `Basic ${basicAuth}` },
          signal: AbortSignal.timeout(10_000),
        }),
        fetch(`https://api.razorpay.com/v1/payments/${encodeURIComponent(paymentId)}`, {
          method: "GET",
          headers: { Authorization: `Basic ${basicAuth}` },
          signal: AbortSignal.timeout(10_000),
        }),
      ]);

      const rzpOrder = await orderRes.json();
      if (!orderRes.ok || !rzpOrder?.id) {
        console.error("Razorpay order fetch failed", orderRes.status, rzpOrder?.error?.code ?? "");
        return json({ error: "Could not fetch order from Razorpay" }, 502);
      }

      const rzpPayment = await paymentRes.json();
      if (!paymentRes.ok || !rzpPayment?.id) {
        console.error("Razorpay payment fetch failed", paymentRes.status, rzpPayment?.error?.code ?? "");
        return json({ error: "Could not fetch payment from Razorpay" }, 502);
      }

      const orderShopId = String(rzpOrder?.notes?.shop_id ?? "").trim();
      if (!orderShopId || orderShopId !== shopId) {
        return json({ error: "Order does not belong to this shop" }, 403);
      }

      if (String(rzpPayment?.order_id ?? "").trim() !== orderId) {
        return json({ error: "Payment does not match order" }, 400);
      }

      const payStatus = String(rzpPayment?.status ?? "").trim().toLowerCase();
      if (payStatus !== "captured") {
        return json({ error: "Payment has not been captured yet" }, 400);
      }

      const currency = String(rzpPayment?.currency ?? rzpOrder?.currency ?? "").trim().toUpperCase();
      if (currency !== "INR") {
        return json({ error: "Unsupported payment currency" }, 400);
      }

      const resolvedPlan = String(rzpOrder?.notes?.plan_code ?? "").trim();
      const planSpec = PLAN_CATALOG[resolvedPlan];
      if (!planSpec) {
        return json({ error: "Unknown plan on order" }, 400);
      }

      if (Number(rzpPayment?.amount) !== planSpec.amountPaise) {
        return json({ error: "Payment amount does not match plan price" }, 400);
      }

      // Single transactional RPC: claims payment_id + row-locks shop_subscriptions + stacks days.
      const { data: rpcRows, error: rpcErr } = await admin.rpc("apply_razorpay_prepaid_payment", {
        p_payment_id: paymentId,
        p_order_id: orderId,
        p_shop_id: shopId,
        p_plan_code: resolvedPlan,
        p_amount_paise: planSpec.amountPaise,
        p_duration_days: planSpec.durationDays,
        p_source: "verify",
      });

      if (rpcErr) {
        console.error("Failed to apply verified prepaid order atomically", rpcErr);
        return json({ error: "Failed to save subscription state" }, 500);
      }

      const resultRow = Array.isArray(rpcRows) ? rpcRows[0] : rpcRows;
      return json({
        ok: true,
        duplicate: resultRow?.applied === false,
        subscription: resultRow?.subscription ?? null,
      });
    }

    // --- Path B: Legacy Razorpay Subscription fallback ---
    const { data: existingSub, error: readErr } = await admin
      .from("shop_subscriptions")
      .select("shop_id, plan_code, status, razorpay_subscription_id, current_period_end, grace_until, trial_ends_at, last_payment_id, updated_at")
      .eq("shop_id", shopId)
      .maybeSingle();

    if (readErr) {
      console.error("Failed to read subscription row", readErr);
      return json({ error: "Unable to read subscription state" }, 500);
    }

    const subscriptionId = String(body?.subscription_id ?? existingSub?.razorpay_subscription_id ?? "").trim();
    if (!subscriptionId) {
      return json({ error: "Missing order_id or subscription_id" }, 400);
    }
    if (!SUB_ID_REGEX.test(subscriptionId)) {
      return json({ error: "Invalid subscription_id format" }, 400);
    }

    if (paymentId && signature) {
      const signedPayload = `${paymentId}|${subscriptionId}`;
      const validSig = await verifyHmacSha256(rzpKeySecret, signedPayload, signature);
      if (!validSig) {
        return json({ error: "Invalid payment signature" }, 400);
      }
    }

    const rzpRes = await fetch(`https://api.razorpay.com/v1/subscriptions/${encodeURIComponent(subscriptionId)}`, {
      method: "GET",
      headers: { Authorization: `Basic ${basicAuth}` },
      signal: AbortSignal.timeout(10_000),
    });

    const rzpSub = await rzpRes.json();
    if (!rzpRes.ok || !rzpSub?.id) {
      console.error("Razorpay subscription fetch failed", rzpRes.status, rzpSub?.error?.code ?? "");
      return json({ error: "Could not fetch subscription from Razorpay" }, 502);
    }

    const rzpNoteShopId = String(rzpSub?.notes?.shop_id ?? "").trim();
    if (!rzpNoteShopId || rzpNoteShopId !== shopId) {
      return json({ error: "Subscription does not belong to this shop" }, 403);
    }

    // Do not overwrite an active higher-tier Family Pro prepaid pass with a legacy subscription upsert.
    const existingPlanSpec = PLAN_CATALOG[String(existingSub?.plan_code ?? "")];
    const existingEndMs = existingSub?.current_period_end ? Date.parse(existingSub.current_period_end) : 0;
    const hasActiveFamilyPrepaid =
      existingSub?.status === "active" &&
      existingPlanSpec?.tier === "family" &&
      Number.isFinite(existingEndMs) &&
      existingEndMs > Date.now() &&
      Boolean(existingSub?.last_payment_id);

    if (hasActiveFamilyPrepaid) {
      return json({
        ok: true,
        preserved: true,
        subscription: existingSub,
      });
    }

    const notePlan = String(rzpSub?.notes?.plan_code ?? "").trim();
    const resolvedPlan = PLAN_CATALOG[notePlan]
      ? notePlan
      : (existingSub?.plan_code ?? "monthly_199");

    const rzpStatus = String(rzpSub?.status ?? "").trim().toLowerCase();
    const mappedStatus = mapRazorpayStatus(rzpStatus) ?? existingSub?.status ?? "created";

    const fallbackDays = PLAN_CATALOG[resolvedPlan]?.durationDays ?? 30;
    const periodEndIso =
      toIsoOrNull(rzpSub?.current_end) ??
      toIsoOrNull(rzpSub?.charge_at) ??
      (mappedStatus === "active"
        ? (existingSub?.current_period_end ?? new Date(Date.now() + fallbackDays * DAY_MS).toISOString())
        : (existingSub?.current_period_end ?? null));

    const graceIso =
      mappedStatus === "cancelled" || mappedStatus === "completed"
        ? null
        : periodEndIso
          ? new Date(Date.parse(periodEndIso) + GRACE_MS).toISOString()
          : (existingSub?.grace_until ?? null);

    const updatedRow = {
      shop_id: shopId,
      plan_code: resolvedPlan,
      status: mappedStatus,
      razorpay_subscription_id: String(rzpSub.id),
      razorpay_customer_id: rzpSub?.customer_id ?? null,
      current_period_end: periodEndIso,
      grace_until: graceIso,
      updated_at: new Date().toISOString(),
    };

    const { data: saved, error: upsertErr } = await admin
      .from("shop_subscriptions")
      .upsert(updatedRow, { onConflict: "shop_id" })
      .select("*")
      .single();

    if (upsertErr) {
      console.error("Failed to save verified subscription", upsertErr);
      return json({ error: "Failed to save subscription state" }, 500);
    }

    return json({ ok: true, subscription: saved });
  } catch (err) {
    console.error("verify-razorpay-subscription error", err);
    return json({ error: "Unexpected error" }, 500);
  }
  })();
  if (req.method !== "OPTIONS") {
    const __level = __res.status >= 500 ? "error" : __res.status >= 400 ? "warn" : "info";
    const __line = JSON.stringify({
      level: __level,
      fn: "verify-razorpay-subscription",
      request_id: __reqId,
      method: req.method,
      status: __res.status,
      duration_ms: Date.now() - __startedAt,
      ts: new Date().toISOString(),
    });
    if (__level === "error") console.error(__line);
    else if (__level === "warn") console.warn(__line);
    else console.log(__line);
  }
  return __res;
});

function mapRazorpayStatus(raw: string): string | null {
  switch (raw) {
    case "active":
    case "authenticated":
      return "active";
    case "pending":
      return "pending";
    case "halted":
      return "halted";
    case "cancelled":
      return "cancelled";
    case "completed":
      return "completed";
    case "created":
      return "created";
    default:
      return null;
  }
}

function toIsoOrNull(epochSeconds: unknown): string | null {
  const num = Number(epochSeconds);
  if (!Number.isFinite(num) || num <= 0) return null;
  return new Date(num * 1000).toISOString();
}

async function verifyHmacSha256(secret: string, body: string, signatureHex: string): Promise<boolean> {
  const normalizedSig = signatureHex.toLowerCase();
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const mac = await crypto.subtle.sign("HMAC", key, enc.encode(body));
  const expected = Array.from(new Uint8Array(mac))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  if (expected.length !== normalizedSig.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) {
    diff |= expected.charCodeAt(i) ^ normalizedSig.charCodeAt(i);
  }
  return diff === 0;
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
