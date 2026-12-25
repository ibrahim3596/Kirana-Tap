import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const GRACE_MS = 7 * 24 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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
  if (req.method !== "POST") {
    return new Response("Method not allowed", { status: 405 });
  }

  const webhookSecret = Deno.env.get("RAZORPAY_WEBHOOK_SECRET") ?? "";
  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!webhookSecret || !supabaseUrl || !serviceRoleKey) {
    return json({ error: "Server webhook configuration incomplete" }, 500);
  }

  const rawBody = await req.text();
  const signature = (req.headers.get("X-Razorpay-Signature") ?? "").trim().toLowerCase();
  if (!signature || !(await verifyHmacSha256(webhookSecret, rawBody, signature))) {
    return json({ error: "Invalid webhook signature" }, 401);
  }

  const eventId = (req.headers.get("x-razorpay-event-id") ?? "").trim();
  let payload: Record<string, unknown>;
  try {
    payload = JSON.parse(rawBody);
  } catch {
    return json({ error: "Malformed JSON payload" }, 400);
  }

  const eventType = String(payload?.event ?? "");
  const eventCreatedAtIso = toIsoOrNull(payload?.created_at);
  const eventPayload = payload?.payload as Record<string, unknown> | undefined;
  const admin = createClient(supabaseUrl, serviceRoleKey);

  // --- Path A: Prepaid One-Time Razorpay Orders (Subscriptions v2) ---
  if (eventType === "order.paid" || eventType === "payment.captured") {
    const orderEntity = (eventPayload?.order as Record<string, unknown> | undefined)?.entity as
      | Record<string, unknown>
      | undefined;
    const paymentEntity = (eventPayload?.payment as Record<string, unknown> | undefined)?.entity as
      | Record<string, unknown>
      | undefined;

    const paymentId = String(paymentEntity?.id ?? "").trim();
    const orderId = String(orderEntity?.id ?? paymentEntity?.order_id ?? "").trim();
    const notes: Record<string, unknown> = {
      ...((paymentEntity?.notes as Record<string, unknown> | undefined) ?? {}),
      ...((orderEntity?.notes as Record<string, unknown> | undefined) ?? {}),
    };

    const shopId = String(notes?.shop_id ?? "").trim();
    const resolvedPlan = String(notes?.plan_code ?? "").trim();
    const planSpec = PLAN_CATALOG[resolvedPlan];

    if (!paymentId || !orderId || !UUID_REGEX.test(shopId) || !planSpec) {
      console.warn(JSON.stringify({
        level: "warn",
        fn: "razorpay-webhook",
        request_id: __reqId,
        event: "ignored",
        reason: "missing_prepaid_order_metadata",
        webhook_event: eventType,
        payment_id: paymentId,
        order_id: orderId,
        shop_id: shopId,
        plan_code: resolvedPlan,
        ts: new Date().toISOString(),
      }));
      return json({ ok: true, ignored: "missing_prepaid_order_metadata" });
    }

    const currency = String(paymentEntity?.currency ?? orderEntity?.currency ?? "").trim().toUpperCase();
    if (currency !== "INR") {
      console.warn(JSON.stringify({
        level: "warn",
        fn: "razorpay-webhook",
        request_id: __reqId,
        event: "ignored",
        reason: "unsupported_currency",
        webhook_event: eventType,
        payment_id: paymentId,
        order_id: orderId,
        shop_id: shopId,
        currency,
        ts: new Date().toISOString(),
      }));
      return json({ ok: true, ignored: "unsupported_currency" });
    }

    const paidAmount = Number(paymentEntity?.amount ?? orderEntity?.amount_paid ?? orderEntity?.amount);
    if (!Number.isFinite(paidAmount) || paidAmount !== planSpec.amountPaise) {
      console.warn(JSON.stringify({
        level: "warn",
        fn: "razorpay-webhook",
        request_id: __reqId,
        event: "ignored",
        reason: "amount_mismatch",
        webhook_event: eventType,
        payment_id: paymentId,
        order_id: orderId,
        shop_id: shopId,
        paid_amount: paidAmount,
        expected_amount: planSpec.amountPaise,
        ts: new Date().toISOString(),
      }));
      return json({ ok: true, ignored: "amount_mismatch" });
    }

    const { data: rpcRows, error: rpcErr } = await admin.rpc("apply_razorpay_prepaid_payment", {
      p_payment_id: paymentId,
      p_order_id: orderId,
      p_shop_id: shopId,
      p_plan_code: resolvedPlan,
      p_amount_paise: planSpec.amountPaise,
      p_duration_days: planSpec.durationDays,
      p_source: "webhook",
      p_event_id: eventId || null,
      p_event_created_at: eventCreatedAtIso,
    });

    if (rpcErr) {
      console.error("Failed to apply prepaid order webhook atomically", rpcErr);
      return json({ error: "Failed to update subscription" }, 500);
    }

    if (eventId) {
      const { error: eventErr } = await admin.from("razorpay_webhook_events").insert({
        event_id: eventId,
        shop_id: shopId,
        event_type: eventType,
        event_created_at: eventCreatedAtIso,
      });
      if (eventErr && eventErr.code !== "23505") {
        console.error("Failed to record webhook event", eventErr);
      }
    }

    const resultRow = Array.isArray(rpcRows) ? rpcRows[0] : rpcRows;
    return json({ ok: true, duplicate: resultRow?.applied === false, activated_order: orderId });
  }

  // --- Path B: Legacy Razorpay Subscription events ---
  const subEntity = eventPayload?.subscription as Record<string, unknown> | undefined;
  const entity = subEntity?.entity as Record<string, unknown> | undefined;
  const subId = String(entity?.id ?? "").trim();

  if (!subId) {
    return json({ ok: true });
  }

  const { data: bySubId, error: lookupErr } = await admin
    .from("shop_subscriptions")
    .select("shop_id, plan_code, status, current_period_end, razorpay_subscription_id, last_webhook_event_id, last_webhook_created_at")
    .eq("razorpay_subscription_id", subId)
    .maybeSingle();

  if (lookupErr) {
    console.error("Webhook subscription lookup failed", lookupErr);
    return json({ error: "Subscription lookup failed" }, 500);
  }

  let existing = bySubId;
  let shopId = existing?.shop_id ?? "";

  if (!shopId) {
    const notes = entity?.notes as Record<string, unknown> | undefined;
    const noteShopId = String(notes?.shop_id ?? "").trim();
    if (!UUID_REGEX.test(noteShopId)) {
      return json({ ok: true });
    }
    const { data: byShopId, error: shopLookupErr } = await admin
      .from("shop_subscriptions")
      .select("shop_id, plan_code, status, current_period_end, razorpay_subscription_id, last_webhook_event_id, last_webhook_created_at")
      .eq("shop_id", noteShopId)
      .maybeSingle();

    if (shopLookupErr) {
      console.error("Webhook shop lookup failed", shopLookupErr);
      return json({ error: "Subscription lookup failed" }, 500);
    }

    if (
      byShopId?.razorpay_subscription_id &&
      byShopId.razorpay_subscription_id !== subId
    ) {
      return json({ ok: true, ignored: "conflicting_subscription" });
    }
    existing = byShopId;
    shopId = noteShopId;
  }

  const HANDLED_EVENTS = new Set([
    "subscription.authenticated",
    "subscription.activated",
    "subscription.charged",
    "subscription.pending",
    "subscription.halted",
    "subscription.cancelled",
    "subscription.completed",
  ]);
  if (!HANDLED_EVENTS.has(eventType)) {
    return json({ ok: true, ignored: eventType });
  }

  if (eventId && existing?.last_webhook_event_id === eventId) {
    return json({ ok: true, duplicate: true });
  }

  if (eventId) {
    const { data: seenEvent, error: seenErr } = await admin
      .from("razorpay_webhook_events")
      .select("event_id")
      .eq("event_id", eventId)
      .maybeSingle();
    if (seenErr) {
      console.error("Failed to check webhook event idempotency", seenErr);
      return json({ error: "Webhook event check failed" }, 500);
    }
    if (seenEvent) {
      return json({ ok: true, duplicate: true });
    }
  }

  if (
    existing?.last_webhook_created_at &&
    eventCreatedAtIso &&
    Date.parse(existing.last_webhook_created_at) > Date.parse(eventCreatedAtIso)
  ) {
    return json({ ok: true, stale: true });
  }

  const notes = entity?.notes as Record<string, unknown> | undefined;
  const notePlan = String(notes?.plan_code ?? "").trim();
  const hasValidNotePlan = Boolean(PLAN_CATALOG[notePlan]);
  const existingSpec = PLAN_CATALOG[String(existing?.plan_code ?? "")];
  const existingEndMs = existing?.current_period_end ? Date.parse(existing.current_period_end) : 0;
  const hasActiveFamily =
    existing?.status === "active" &&
    existingSpec?.tier === "family" &&
    Number.isFinite(existingEndMs) &&
    existingEndMs > Date.now();
  const resolvedPlan =
    hasValidNotePlan && !(hasActiveFamily && PLAN_CATALOG[notePlan].tier === "solo")
      ? notePlan
      : (existing?.plan_code ?? "monthly_199");
  const fallbackDays = PLAN_CATALOG[resolvedPlan]?.durationDays ?? 30;
  const isActiveEvent =
    eventType === "subscription.authenticated" ||
    eventType === "subscription.activated" ||
    eventType === "subscription.charged";

  const periodEndIso =
    toIsoOrNull(entity?.current_end) ??
    toIsoOrNull(entity?.charge_at) ??
    existing?.current_period_end ??
    (isActiveEvent ? new Date(Date.now() + fallbackDays * DAY_MS).toISOString() : null);
  const graceIso = periodEndIso
    ? new Date(Date.parse(periodEndIso) + GRACE_MS).toISOString()
    : null;

  const patch: Record<string, unknown> = {
    razorpay_subscription_id: subId,
    razorpay_customer_id: entity?.customer_id ?? null,
    last_webhook_event_id: eventId || null,
    last_webhook_created_at: eventCreatedAtIso ?? existing?.last_webhook_created_at ?? null,
    updated_at: new Date().toISOString(),
  };

  if (hasValidNotePlan || !existing) {
    patch.plan_code = resolvedPlan;
  }

  switch (eventType) {
    case "subscription.authenticated":
    case "subscription.activated":
    case "subscription.charged":
      patch.status = "active";
      if (periodEndIso) patch.current_period_end = periodEndIso;
      if (graceIso) patch.grace_until = graceIso;
      break;
    case "subscription.pending":
      patch.status = "pending";
      if (graceIso) patch.grace_until = graceIso;
      break;
    case "subscription.halted":
      patch.status = "halted";
      if (graceIso) patch.grace_until = graceIso;
      break;
    case "subscription.cancelled":
      patch.status = "cancelled";
      if (periodEndIso) patch.current_period_end = periodEndIso;
      patch.grace_until = null;
      break;
    case "subscription.completed":
      patch.status = "completed";
      if (periodEndIso) patch.current_period_end = periodEndIso;
      patch.grace_until = null;
      break;
  }

  const { error } = await admin
    .from("shop_subscriptions")
    .upsert({ shop_id: shopId, ...patch }, { onConflict: "shop_id" });

  if (error) {
    console.error("Failed to update subscription from webhook", error);
    return json({ error: "Failed to update subscription" }, 500);
  }

  if (eventId) {
    const { error: eventErr } = await admin.from("razorpay_webhook_events").insert({
      event_id: eventId,
      shop_id: shopId,
      event_type: eventType,
      event_created_at: eventCreatedAtIso,
    });
    if (eventErr && eventErr.code !== "23505") {
      console.error("Failed to record webhook event", eventErr);
    }
  }

  return json({ ok: true });
  })();
  if (req.method !== "OPTIONS") {
    const __level = __res.status >= 500 ? "error" : __res.status >= 400 ? "warn" : "info";
    const __line = JSON.stringify({
      level: __level,
      fn: "razorpay-webhook",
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
    headers: { "Content-Type": "application/json" },
  });
}
