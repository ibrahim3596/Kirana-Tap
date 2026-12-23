import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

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
    const monthlyPlanId = Deno.env.get("RAZORPAY_PLAN_MONTHLY_199") ?? "";
    const annualPlanId = Deno.env.get("RAZORPAY_PLAN_ANNUAL_1999") ?? "";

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
    const planCode = String(body?.plan_code ?? "").trim();
    if (!UUID_REGEX.test(shopId) || (planCode !== "monthly_199" && planCode !== "annual_1999")) {
      return json({ error: "Invalid shop_id or plan_code" }, 400);
    }

    const { data: isOwner, error: ownerErr } = await userClient.rpc("is_shop_owner", {
      p_shop_id: shopId,
    });
    if (ownerErr || !isOwner) {
      return json({ error: "Only the shop owner can manage subscriptions" }, 403);
    }

    const admin = createClient(supabaseUrl, serviceRoleKey);
    const { data: existingSub, error: readErr } = await admin
      .from("shop_subscriptions")
      .select("status, plan_code, current_period_end, razorpay_subscription_id")
      .eq("shop_id", shopId)
      .maybeSingle();

    if (readErr) {
      console.error("Failed to read existing subscription", readErr);
      return json({ error: "Unable to verify current subscription state" }, 500);
    }

    const periodEndMs = existingSub?.current_period_end ? Date.parse(existingSub.current_period_end) : 0;
    if (
      existingSub?.status === "active" &&
      Number.isFinite(periodEndMs) &&
      periodEndMs > Date.now() &&
      existingSub.plan_code === planCode
    ) {
      return json({ error: "Shop already has an active subscription" }, 409);
    }

    const planId = planCode === "annual_1999" ? annualPlanId : monthlyPlanId;
    if (!planId) {
      return json({ error: "Selected billing plan is not configured" }, 500);
    }

    const totalCount = planCode === "annual_1999" ? 10 : 60;
    const basicAuth = btoa(`${rzpKeyId}:${rzpKeySecret}`);
    const rzpRes = await fetch("https://api.razorpay.com/v1/subscriptions", {
      method: "POST",
      headers: {
        Authorization: `Basic ${basicAuth}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        plan_id: planId,
        total_count: totalCount,
        customer_notify: 1,
        notes: {
          shop_id: shopId,
          plan_code: planCode,
        },
      }),
    });

    const sub = await rzpRes.json();
    if (!rzpRes.ok || !sub?.id) {
      console.error("Razorpay subscription creation failed", rzpRes.status, sub?.error?.code ?? "");
      return json({ error: "Razorpay subscription creation failed" }, 502);
    }

    if (existingSub?.status !== "active") {
      const preservedStatus = existingSub?.status === "trial" ? "trial" : "created";

      const { error: upsertErr } = await admin.from("shop_subscriptions").upsert(
        {
          shop_id: shopId,
          plan_code: planCode,
          status: preservedStatus,
          razorpay_subscription_id: sub.id,
          updated_at: new Date().toISOString(),
        },
        { onConflict: "shop_id" },
      );

      if (upsertErr) {
        console.error("Failed to persist subscription row", upsertErr);
        return json({ error: "Failed to save subscription state" }, 500);
      }
    }

    return json({
      subscription_id: sub.id,
      short_url: sub.short_url ?? "",
      plan_code: planCode,
      key_id: rzpKeyId,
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
