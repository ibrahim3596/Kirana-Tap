import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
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
    const token = authHeader.slice("Bearer ".length).trim();
    if (!token) {
      return json({ error: "Missing Bearer token" }, 401);
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";

    if (!supabaseUrl || !supabaseAnonKey || !serviceRoleKey) {
      return json({ error: "Server configuration incomplete" }, 500);
    }

    const userClient = createClient(supabaseUrl, supabaseAnonKey, {
      global: { headers: { Authorization: `Bearer ${token}` } },
    });
    const { data: userData, error: userErr } = await userClient.auth.getUser(token);
    if (userErr || !userData?.user?.id) {
      return json({ error: "Unauthorized" }, 401);
    }
    const userId = userData.user.id;

    const adminClient = createClient(supabaseUrl, serviceRoleKey);

    // 1. Atomically remove memberships, clear invite refs, and transfer or delete shops.
    const { data: cleanupData, error: cleanupErr } = await adminClient.rpc(
      "delete_user_account_data",
      { p_user_id: userId },
    );

    if (cleanupErr) {
      console.error("Failed to atomically clean up user account data", userId, cleanupErr);
      return json({ error: "Failed to delete shop data" }, 500);
    }

    const deletedShopIds = Array.isArray(cleanupData?.deleted_shop_ids)
      ? cleanupData.deleted_shop_ids.map((id: unknown) => String(id))
      : [];

    // 2. Permanently delete the Supabase Auth user.
    const { error: deleteUserErr } = await adminClient.auth.admin.deleteUser(userId);
    if (deleteUserErr) {
      console.error("Failed to delete auth user", userId, deleteUserErr);
      return json({ error: "Failed to delete cloud account" }, 500);
    }

    return json({ deleted: true, deleted_shop_ids: deletedShopIds }, 200);
  } catch (err) {
    console.error("delete-account error", err);
    return json({ error: "Unexpected error" }, 500);
  }
  })();
  if (req.method !== "OPTIONS") {
    const __level = __res.status >= 500 ? "error" : __res.status >= 400 ? "warn" : "info";
    const __line = JSON.stringify({
      level: __level,
      fn: "delete-account",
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

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
