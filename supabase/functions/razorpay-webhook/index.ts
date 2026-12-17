import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const GRACE_MS = 7 * 24 * 60 * 60 * 1000;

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
  const signature = req.headers.get("X-Razorpay-Signature") ?? "";
  if (!signature || !(await verifyHmacSha256(webhookSecret, rawBody, signature))) {
    return json({ error: "Invalid webhook signature" }, 401);
  }

  const eventId = req.headers.get("x-razorpay-event-id") ?? "";
  let payload: Record<string, unknown>;
  try {
    payload = JSON.parse(rawBody);
  } catch {
    return json({ error: "Malformed JSON payload" }, 400);
  }
  const eventType = String(payload?.event ?? "");
  const subEntity = payload?.payload?.subscription?.entity;
  const subId = String(subEntity?.id ?? "").trim();

  if (!subId) {
    return json({ ok: true });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey);
  const { data: existing } = await admin
    .from("shop_subscriptions")
    .select("shop_id, current_period_end, last_webhook_event_id")
    .eq("razorpay_subscription_id", subId)
    .maybeSingle();

  const noteShopId = String(subEntity?.notes?.shop_id ?? "").trim();
  const shopId = existing?.shop_id ?? noteShopId;
  if (!shopId) {
    return json({ ok: true });
  }

  if (eventId && existing?.last_webhook_event_id === eventId) {
    return json({ ok: true, duplicate: true });
  }

  const periodEndIso = toIsoOrNull(subEntity?.current_end) ?? existing?.current_period_end ?? null;
  const periodEndMs = periodEndIso ? Date.parse(periodEndIso) : Date.now();
  const graceIso = new Date(periodEndMs + GRACE_MS).toISOString();

  const patch: Record<string, unknown> = {
    razorpay_subscription_id: subId,
    razorpay_customer_id: subEntity?.customer_id ?? null,
    last_webhook_event_id: eventId || null,
    updated_at: new Date().toISOString(),
  };

  const notePlan = subEntity?.notes?.plan_code;
  if (notePlan === "monthly_199" || notePlan === "annual_1999") {
    patch.plan_code = notePlan;
  }

  switch (eventType) {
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
      break;
    case "subscription.completed":
      patch.status = "completed";
      if (periodEndIso) patch.current_period_end = periodEndIso;
      break;
    default:
      return json({ ok: true, ignored: eventType });
  }

  const { error } = await admin
    .from("shop_subscriptions")
    .upsert({ shop_id: shopId, ...patch }, { onConflict: "shop_id" });

  if (error) {
    return json({ error: error.message }, 500);
  }

  return json({ ok: true });
});

function toIsoOrNull(epochSeconds: unknown): string | null {
  const num = Number(epochSeconds);
  if (!Number.isFinite(num) || num <= 0) return null;
  return new Date(num * 1000).toISOString();
}

async function verifyHmacSha256(secret: string, body: string, signatureHex: string): Promise<boolean> {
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
  if (expected.length !== signatureHex.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) {
    diff |= expected.charCodeAt(i) ^ signatureHex.charCodeAt(i);
  }
  return diff === 0;
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}
