import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const GRACE_MS = 7 * 24 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

Deno.serve(async (req: Request) => {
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

    const admin = createClient(supabaseUrl, serviceRoleKey);
    const { data: existingSub, error: readErr } = await admin
      .from("shop_subscriptions")
      .select("shop_id, plan_code, status, razorpay_subscription_id, current_period_end, grace_until, trial_ends_at")
      .eq("shop_id", shopId)
      .maybeSingle();

    if (readErr) {
      console.error("Failed to read subscription row", readErr);
      return json({ error: "Unable to read subscription state" }, 500);
    }

    const subscriptionId = String(body?.subscription_id ?? existingSub?.razorpay_subscription_id ?? "").trim();
    const paymentId = String(body?.payment_id ?? "").trim();
    const signature = String(body?.signature ?? "").trim().toLowerCase();

    if (!subscriptionId) {
      return json({ error: "Missing subscription_id" }, 400);
    }

    if (paymentId && signature) {
      const signedPayload = `${paymentId}|${subscriptionId}`;
      const validSig = await verifyHmacSha256(rzpKeySecret, signedPayload, signature);
      if (!validSig) {
        return json({ error: "Invalid payment signature" }, 400);
      }
    }

    const basicAuth = btoa(`${rzpKeyId}:${rzpKeySecret}`);
    const rzpRes = await fetch(`https://api.razorpay.com/v1/subscriptions/${encodeURIComponent(subscriptionId)}`, {
      method: "GET",
      headers: { Authorization: `Basic ${basicAuth}` },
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

    const notePlan = String(rzpSub?.notes?.plan_code ?? "").trim();
    const resolvedPlan =
      notePlan === "monthly_199" || notePlan === "annual_1999"
        ? notePlan
        : (existingSub?.plan_code ?? "monthly_199");

    const rzpStatus = String(rzpSub?.status ?? "").trim().toLowerCase();
    const mappedStatus = mapRazorpayStatus(rzpStatus) ?? existingSub?.status ?? "created";

    const fallbackDays = resolvedPlan === "annual_1999" ? 365 : 30;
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
