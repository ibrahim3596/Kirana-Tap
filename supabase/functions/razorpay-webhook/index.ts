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
  // Recovers pass activation automatically if the customer's browser or phone drops
  // right after paying UPI/card before verify-razorpay-subscription completes.
  if (eventType === "order.paid" || eventType === "payment.captured") {
    const orderEntity = (eventPayload?.order as Record<string, unknown> | undefined)?.entity as
      | Record<string, unknown>
      | undefined;
    const paymentEntity = (eventPayload?.payment as Record<string, unknown> | undefined)?.entity as
      | Record<string, unknown>
      | undefined;

    const paymentId = String(paymentEntity?.id ?? "").trim();
    const orderId = String(orderEntity?.id ?? paymentEntity?.order_id ?? "").trim();
    const notes =
      (orderEntity?.notes as Record<string, unknown> | undefined) ??
      (paymentEntity?.notes as Record<string, unknown> | undefined);

    const shopId = String(notes?.shop_id ?? "").trim();
    const resolvedPlan = String(notes?.plan_code ?? "").trim();
    const planSpec = PLAN_CATALOG[resolvedPlan];

    // Ignore non-KiranaTap or legacy subscription payment.captured events lacking prepaid notes.
    if (!paymentId || !orderId || !UUID_REGEX.test(shopId) || !planSpec) {
      return json({ ok: true, ignored: "missing_prepaid_order_metadata" });
    }

    const paidAmount = Number(paymentEntity?.amount ?? orderEntity?.amount_paid ?? orderEntity?.amount);
    if (!Number.isFinite(paidAmount) || paidAmount !== planSpec.amountPaise) {
      console.error("Webhook prepaid amount mismatch", { paymentId, orderId, paidAmount, expected: planSpec.amountPaise });
      return json({ ok: true, ignored: "amount_mismatch" });
    }

    // Atomic idempotency claim shared with verify-razorpay-subscription.
    const { error: claimErr } = await admin.from("applied_razorpay_payments").insert({
      payment_id: paymentId,
      order_id: orderId,
      shop_id: shopId,
      plan_code: resolvedPlan,
      amount_paise: planSpec.amountPaise,
      source: "webhook",
    });

    if (claimErr) {
      if (claimErr.code === "23505") {
        return json({ ok: true, duplicate: true });
      }
      console.error("Failed to claim webhook payment idempotency", claimErr);
      return json({ error: "Payment idempotency claim failed" }, 500);
    }

    const { data: existingSub, error: subErr } = await admin
      .from("shop_subscriptions")
      .select("shop_id, plan_code, status, current_period_end, last_webhook_created_at")
      .eq("shop_id", shopId)
      .maybeSingle();

    if (subErr) {
      console.error("Failed to read subscription row in order webhook", subErr);
      await admin.from("applied_razorpay_payments").delete().eq("payment_id", paymentId);
      return json({ error: "Subscription lookup failed" }, 500);
    }

    const nowMs = Date.now();
    const existingEndMs = existingSub?.current_period_end ? Date.parse(existingSub.current_period_end) : 0;
    const hasActivePaidPeriod =
      existingSub?.status === "active" && Number.isFinite(existingEndMs) && existingEndMs > nowMs;
    const baseMs = hasActivePaidPeriod ? existingEndMs : nowMs;
    const newPeriodEndMs = baseMs + planSpec.durationDays * DAY_MS;
    const graceUntilMs = newPeriodEndMs + GRACE_MS;

    // Never downgrade an active Family Pro shop to Solo Pro on webhook activation.
    const existingSpec = PLAN_CATALOG[String(existingSub?.plan_code ?? "")];
    const effectivePlan =
      hasActivePaidPeriod && existingSpec?.tier === "family" && planSpec.tier === "solo"
        ? String(existingSub!.plan_code)
        : resolvedPlan;

    const { error: upsertErr } = await admin
      .from("shop_subscriptions")
      .upsert(
        {
          shop_id: shopId,
          plan_code: effectivePlan,
          status: "active",
          current_period_end: new Date(newPeriodEndMs).toISOString(),
          grace_until: new Date(graceUntilMs).toISOString(),
          last_payment_id: paymentId,
          last_webhook_event_id: eventId || null,
          last_webhook_created_at: eventCreatedAtIso ?? existingSub?.last_webhook_created_at ?? null,
          updated_at: new Date(nowMs).toISOString(),
        },
        { onConflict: "shop_id" },
      );

    if (upsertErr) {
      console.error("Failed to update subscription from prepaid order webhook", upsertErr);
      await admin.from("applied_razorpay_payments").delete().eq("payment_id", paymentId);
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

    return json({ ok: true, activated_order: orderId });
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
    .select("shop_id, plan_code, current_period_end, razorpay_subscription_id, last_webhook_event_id, last_webhook_created_at")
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
      .select("shop_id, plan_code, current_period_end, razorpay_subscription_id, last_webhook_event_id, last_webhook_created_at")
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
  const resolvedPlan = hasValidNotePlan ? notePlan : (existing?.plan_code ?? "monthly_199");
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
  const periodEndMs = periodEndIso ? Date.parse(periodEndIso) : Date.now();
  const graceIso = new Date(periodEndMs + GRACE_MS).toISOString();

  const patch: Record<string, unknown> = {
    razorpay_subscription_id: subId,
    razorpay_customer_id: entity?.customer_id ?? null,
    last_webhook_event_id: eventId || null,
    last_webhook_created_at: eventCreatedAtIso ?? existing?.last_webhook_created_at ?? null,
    updated_at: new Date().toISOString(),
  };

  if (hasValidNotePlan) {
    patch.plan_code = notePlan;
  }

  switch (eventType) {
    case "subscription.authenticated":
    case "subscription.activated":
    case "subscription.charged":
      patch.status = "active";
      if (periodEndIso) patch.current_period_end = periodEndIso;
      patch.grace_until = graceIso;
      break;
    case "subscription.pending":
      patch.status = "pending";
      patch.grace_until = graceIso;
      break;
    case "subscription.halted":
      patch.status = "halted";
      patch.grace_until = graceIso;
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
