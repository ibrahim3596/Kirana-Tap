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

    // 1. Collect all shops this user belongs to.
    const { data: memberships, error: memReadErr } = await adminClient
      .from("shop_members")
      .select("shop_id")
      .eq("user_id", userId);

    if (memReadErr) {
      console.error("Failed to fetch shop_members for deletion", memReadErr);
      return json({ error: "Failed to load shop memberships" }, 500);
    }

    const shopIds = [...new Set((memberships ?? []).map((row) => String(row.shop_id)).filter(Boolean))];

    // 2. Remove caller's memberships first.
    const { error: memDelErr } = await adminClient
      .from("shop_members")
      .delete()
      .eq("user_id", userId);

    if (memDelErr) {
      console.error("Failed to delete caller shop_members", memDelErr);
      return json({ error: "Failed to remove shop memberships" }, 500);
    }

    // 3. Clear used_by references on shop_invites (non-cascading FK to auth.users).
    const { error: inviteUsedErr } = await adminClient
      .from("shop_invites")
      .update({ used_by: null })
      .eq("used_by", userId);

    if (inviteUsedErr) {
      console.error("Failed to clear shop_invites used_by user", inviteUsedErr);
      return json({ error: "Failed to update shop invite history" }, 500);
    }

    // 4. For each shop: delete if 0 members remain; otherwise deterministically transfer
    //    ownership to an existing owner or the earliest-joined remaining member.
    const deletedShopIds: string[] = [];
    const transferOrDeleteShop = async (shopId: string): Promise<string | null> => {
      const { data: remainingMembers, error: remErr } = await adminClient
        .from("shop_members")
        .select("user_id, role, joined_at")
        .eq("shop_id", shopId)
        .order("joined_at", { ascending: true });

      if (remErr) {
        console.error("Failed to check remaining members for shop", shopId, remErr);
        return "Failed to verify shared shop members";
      }

      if (!remainingMembers || remainingMembers.length === 0) {
        const { error: shopDelErr } = await adminClient
          .from("shops")
          .delete()
          .eq("id", shopId);

        if (shopDelErr) {
          console.error("Failed to delete sole-member shop", shopId, shopDelErr);
          return "Failed to delete shop data";
        }
        if (!deletedShopIds.includes(shopId)) {
          deletedShopIds.push(shopId);
        }
        return null;
      }

      const existingOwner = remainingMembers.find((m) => String(m.role) === "owner");
      const nextOwnerId = String((existingOwner ?? remainingMembers[0]).user_id);

      if (!existingOwner) {
        const { error: promoteErr } = await adminClient
          .from("shop_members")
          .update({ role: "owner" })
          .eq("shop_id", shopId)
          .eq("user_id", nextOwnerId);

        if (promoteErr) {
          console.error("Failed to promote remaining member to owner", shopId, promoteErr);
          return "Failed to promote shared shop owner";
        }
      }

      // Reassign active shop invites created by departing user on shared shops to nextOwnerId
      const { error: inviteTransferErr } = await adminClient
        .from("shop_invites")
        .update({ created_by: nextOwnerId })
        .eq("shop_id", shopId)
        .eq("created_by", userId);

      if (inviteTransferErr) {
        console.error("Failed to reassign shared shop invites", shopId, inviteTransferErr);
        return "Failed to transfer shared shop invites";
      }

      const { error: transferErr } = await adminClient
        .from("shops")
        .update({ created_by: nextOwnerId })
        .eq("id", shopId)
        .eq("created_by", userId);

      if (transferErr) {
        console.error("Failed to transfer shops.created_by for shared shop", shopId, transferErr);
        return "Failed to transfer shared shop ownership";
      }

      return null;
    };

    for (const shopId of shopIds) {
      const errMsg = await transferOrDeleteShop(shopId);
      if (errMsg) return json({ error: errMsg }, 500);
    }

    // Handle any orphaned shop row created_by userId where user was already absent from shop_members.
    const { data: createdShops, error: createdShopsErr } = await adminClient
      .from("shops")
      .select("id")
      .eq("created_by", userId);

    if (createdShopsErr) {
      console.error("Failed to check shops created_by user", createdShopsErr);
      return json({ error: "Failed to verify owned shops" }, 500);
    }

    for (const shop of createdShops ?? []) {
      const shopId = String(shop.id);
      if (shopIds.includes(shopId)) continue;
      const errMsg = await transferOrDeleteShop(shopId);
      if (errMsg) return json({ error: errMsg }, 500);
    }

    // Delete any remaining orphaned shop_invites created_by this user
    const { error: leftoverInvitesErr } = await adminClient
      .from("shop_invites")
      .delete()
      .eq("created_by", userId);

    if (leftoverInvitesErr) {
      console.error("Failed to clean up remaining shop_invites", leftoverInvitesErr);
      return json({ error: "Failed to clean up shop invites" }, 500);
    }

    // 5. Permanently delete the Supabase Auth user.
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
