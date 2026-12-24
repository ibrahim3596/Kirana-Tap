import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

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
      .select("shop_id, plan_code, status, razorpay_subscription_id, current_period_end, grace_until, trial_ends_at, last_payment_id, updated_at")
      .eq("shop_id", shopId)
      .maybeSingle();

    if (readErr) {
      console.error("Failed to read subscription row", readErr);
      return json({ error: "Unable to read subscription state" }, 500);
    }

    const orderId = String(body?.order_id ?? "").trim();
    const paymentId = String(body?.payment_id ?? "").trim();
    const signature = String(body?.signature ?? "").trim().toLowerCase();
    const basicAuth = btoa(`${rzpKeyId}:${rzpKeySecret}`);

    // --- Path A: Prepaid One-Time Razorpay Order (Subscriptions v2) ---
    if (orderId) {
      if (!paymentId || !signature) {
        return json({ error: "Missing payment_id or signature" }, 400);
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
        }),
        fetch(`https://api.razorpay.com/v1/payments/${encodeURIComponent(paymentId)}`, {
          method: "GET",
          headers: { Authorization: `Basic ${basicAuth}` },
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
      if (payStatus !== "captured" && payStatus !== "authorized") {
        return json({ error: "Payment has not been completed" }, 400);
      }

      const resolvedPlan = String(rzpOrder?.notes?.plan_code ?? "").trim();
      const planSpec = PLAN_CATALOG[resolvedPlan];
      if (!planSpec) {
        return json({ error: "Unknown plan on order" }, 400);
      }

      if (Number(rzpPayment?.amount) !== planSpec.amountPaise) {
        return json({ error: "Payment amount does not match plan price" }, 400);
      }

      // Atomic idempotency claim via primary key on applied_razorpay_payments.
      // Prevents concurrent webhook + client verify calls from double-stacking days.
      const { error: claimErr } = await admin
        .from("applied_razorpay_payments")
        .insert({
          payment_id: paymentId,
          order_id: orderId,
          shop_id: shopId,
          plan_code: resolvedPlan,
          amount_paise: planSpec.amountPaise,
          source: "verify",
        });

      if (claimErr) {
        if (claimErr.code === "23505") {
          const { data: latestSub } = await admin
            .from("shop_subscriptions")
            .select("*")
            .eq("shop_id", shopId)
            .maybeSingle();
          return json({ ok: true, duplicate: true, subscription: latestSub ?? existingSub });
        }
        console.error("Failed to claim payment idempotency key", claimErr);
        return json({ error: "Failed to record payment idempotency" }, 500);
      }

      // Re-read current subscription right after claiming lock so stacking uses latest period end.
      const { data: freshSub, error: freshErr } = await admin
        .from("shop_subscriptions")
        .select("shop_id, plan_code, status, current_period_end")
        .eq("shop_id", shopId)
        .maybeSingle();

      if (freshErr) {
        console.error("Failed to re-read subscription row after claim", freshErr);
        await admin.from("applied_razorpay_payments").delete().eq("payment_id", paymentId);
        return json({ error: "Unable to read subscription state" }, 500);
      }

      const currentSub = freshSub ?? existingSub;
      const nowMs = Date.now();
      const existingEndMs = currentSub?.current_period_end ? Date.parse(currentSub.current_period_end) : 0;
      const hasActivePaidPeriod =
        currentSub?.status === "active" && Number.isFinite(existingEndMs) && existingEndMs > nowMs;
      const baseMs = hasActivePaidPeriod ? existingEndMs : nowMs;
      const newPeriodEndMs = baseMs + planSpec.durationDays * DAY_MS;
      const graceUntilMs = newPeriodEndMs + GRACE_MS;

      // Never downgrade an active Family Pro shop to Solo Pro if a Solo order was somehow paid.
      const existingSpec = PLAN_CATALOG[String(currentSub?.plan_code ?? "")];
      const effectivePlan =
        hasActivePaidPeriod && existingSpec?.tier === "family" && planSpec.tier === "solo"
          ? String(currentSub!.plan_code)
          : resolvedPlan;

      const updatedRow = {
        shop_id: shopId,
        plan_code: effectivePlan,
        status: "active",
        current_period_end: new Date(newPeriodEndMs).toISOString(),
        grace_until: new Date(graceUntilMs).toISOString(),
        last_payment_id: paymentId,
        updated_at: new Date(nowMs).toISOString(),
      };

      const { data: saved, error: upsertErr } = await admin
        .from("shop_subscriptions")
        .upsert(updatedRow, { onConflict: "shop_id" })
        .select("*")
        .single();

      if (upsertErr) {
        console.error("Failed to save verified prepaid order", upsertErr);
        // Roll back claim so a retry or webhook can apply the payment cleanly.
        await admin.from("applied_razorpay_payments").delete().eq("payment_id", paymentId);
        return json({ error: "Failed to save subscription state" }, 500);
      }

      return json({ ok: true, subscription: saved });
    }

    // --- Path B: Legacy Razorpay Subscription fallback ---
    const subscriptionId = String(body?.subscription_id ?? existingSub?.razorpay_subscription_id ?? "").trim();
    if (!subscriptionId) {
      return json({ error: "Missing order_id or subscription_id" }, 400);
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
