import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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
    const rzpKeyId = Deno.env.get("RAZORPAY_KEY_ID") ?? "";
    const rzpKeySecret = Deno.env.get("RAZORPAY_KEY_SECRET") ?? "";

    if (!supabaseUrl || !supabaseAnonKey || !rzpKeyId || !rzpKeySecret) {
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
    const planCode = String(body?.plan_code ?? "").trim();
    const plan = PLAN_CATALOG[planCode];
    if (!UUID_REGEX.test(shopId) || !plan) {
      return json({ error: "Invalid shop_id or plan_code" }, 400);
    }

    const { data: isOwner, error: ownerErr } = await userClient.rpc("is_shop_owner", {
      p_shop_id: shopId,
    });
    if (ownerErr || !isOwner) {
      return json({ error: "Only the shop owner can manage subscriptions" }, 403);
    }

    // Prevent accidental Solo Pro purchase while an active Family Pro pass still has remaining days.
    if (plan.tier === "solo") {
      const { data: existingSub, error: subErr } = await userClient
        .from("shop_subscriptions")
        .select("plan_code, status, current_period_end")
        .eq("shop_id", shopId)
        .maybeSingle();

      if (subErr) {
        console.error("Failed to check current subscription tier", subErr);
        return json({ error: "Unable to verify current subscription tier" }, 500);
      }

      const existingPlan = PLAN_CATALOG[String(existingSub?.plan_code ?? "")];
      const periodEndMs = existingSub?.current_period_end ? Date.parse(existingSub.current_period_end) : 0;
      if (
        existingSub?.status === "active" &&
        existingPlan?.tier === "family" &&
        Number.isFinite(periodEndMs) &&
        periodEndMs > Date.now()
      ) {
        return json(
          {
            error:
              "This shop has an active Family Pro pass. Renew Family Pro now or wait until it expires to switch to Solo Pro.",
          },
          409,
        );
      }
    }

    // Create prepaid one-time Razorpay Order (no AutoPay mandate, no plan_id needed).
    // Early renewal and Solo -> Family upgrades are allowed even when status === "active".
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
      console.error("Razorpay order creation failed", rzpRes.status, order?.error?.code ?? "");
      return json({ error: "Razorpay order creation failed" }, 502);
    }

    return json({
      order_id: String(order.id),
      amount_paise: plan.amountPaise,
      currency: "INR",
      plan_code: planCode,
      key_id: rzpKeyId,
      subscription_id: "",
      short_url: "",
    });
  } catch (err) {
    console.error("create-razorpay-subscription error", err);
    return json({ error: "Unexpected error" }, 500);
  }
});

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
