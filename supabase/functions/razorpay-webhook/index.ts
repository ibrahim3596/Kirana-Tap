import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const GRACE_MS = 7 * 24 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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
  const subEntity = (payload?.payload as Record<string, unknown> | undefined)?.subscription as
    | Record<string, unknown>
    | undefined;
  const entity = subEntity?.entity as Record<string, unknown> | undefined;
  const subId = String(entity?.id ?? "").trim();

  if (!subId) {
    return json({ ok: true });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey);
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
  const notePlan = notes?.plan_code;
  const hasValidNotePlan = notePlan === "monthly_199" || notePlan === "annual_1999";
  const resolvedPlan = hasValidNotePlan ? notePlan : (existing?.plan_code ?? "monthly_199");
  const fallbackDays = resolvedPlan === "annual_1999" ? 365 : 30;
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
