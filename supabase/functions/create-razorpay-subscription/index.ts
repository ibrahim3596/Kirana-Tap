import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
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

    const body = await req.json();
    const shopId = String(body?.shop_id ?? "").trim();
    const planCode = String(body?.plan_code ?? "").trim();
    if (!shopId || (planCode !== "monthly_199" && planCode !== "annual_1999")) {
      return json({ error: "Invalid shop_id or plan_code" }, 400);
    }

    const { data: isOwner, error: ownerErr } = await userClient.rpc("is_shop_owner", {
      p_shop_id: shopId,
    });
    if (ownerErr || !isOwner) {
      return json({ error: "Only the shop owner can manage subscriptions" }, 403);
    }

    const planId = planCode === "annual_1999" ? annualPlanId : monthlyPlanId;
    if (!planId) {
      return json({ error: `Missing Razorpay plan ID for ${planCode}` }, 500);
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
      return json(
        { error: sub?.error?.description ?? "Razorpay subscription creation failed" },
        502,
      );
    }

    const admin = createClient(supabaseUrl, serviceRoleKey);
    const { error: upsertErr } = await admin.from("shop_subscriptions").upsert(
      {
        shop_id: shopId,
        plan_code: planCode,
        status: "created",
        razorpay_subscription_id: sub.id,
        updated_at: new Date().toISOString(),
      },
      { onConflict: "shop_id" },
    );

    if (upsertErr) {
      return json({ error: upsertErr.message }, 500);
    }

    return json({
      subscription_id: sub.id,
      short_url: sub.short_url ?? "",
      plan_code: planCode,
    });
  } catch (err) {
    return json({ error: err instanceof Error ? err.message : "Unexpected error" }, 500);
  }
});

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
