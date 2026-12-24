import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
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

    // Verify caller identity strictly via their own JWT using the anon client.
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

    // 3. Clean up invites created by or used by this user (non-cascading FKs to auth.users).
    const { error: inviteDelErr } = await adminClient
      .from("shop_invites")
      .delete()
      .eq("created_by", userId);

    if (inviteDelErr) {
      console.error("Failed to delete shop_invites created_by user", inviteDelErr);
      return json({ error: "Failed to clean up shop invites" }, 500);
    }

    const { error: inviteUsedErr } = await adminClient
      .from("shop_invites")
      .update({ used_by: null })
      .eq("used_by", userId);

    if (inviteUsedErr) {
      console.error("Failed to clear shop_invites used_by user", inviteUsedErr);
      return json({ error: "Failed to update shop invite history" }, 500);
    }

    // 4. For each shop: delete if 0 members remain; otherwise reassign created_by if needed.
    const deletedShopIds: string[] = [];
    for (const shopId of shopIds) {
      const { data: remainingMembers, error: remErr } = await adminClient
        .from("shop_members")
        .select("user_id")
        .eq("shop_id", shopId)
        .limit(1);

      if (remErr) {
        console.error("Failed to check remaining members for shop", shopId, remErr);
        return json({ error: "Failed to verify shared shop members" }, 500);
      }

      if (!remainingMembers || remainingMembers.length === 0) {
        // Delete shop row; child tables cascade via ON DELETE CASCADE:
        // shop_members, shop_invites, products, product_barcodes, stock_movements,
        // customers, customer_ledger_entries, sale_bills, sale_bill_lines, returns,
        // expenses, shop_subscriptions, razorpay_webhook_events.
        const { error: shopDelErr } = await adminClient
          .from("shops")
          .delete()
          .eq("id", shopId);

        if (shopDelErr) {
          console.error("Failed to delete sole-member shop", shopId, shopDelErr);
          return json({ error: "Failed to delete shop data" }, 500);
        }
        deletedShopIds.push(shopId);
      } else {
        // Preserve shared family shop; transfer created_by if it pointed at the deleted user.
        const nextOwnerId = String(remainingMembers[0].user_id);
        const { error: transferErr } = await adminClient
          .from("shops")
          .update({ created_by: nextOwnerId })
          .eq("id", shopId)
          .eq("created_by", userId);

        if (transferErr) {
          console.error("Failed to transfer shops.created_by for shared shop", shopId, transferErr);
          return json({ error: "Failed to transfer shared shop ownership" }, 500);
        }
      }
    }

    // Also handle any orphaned shop row created_by userId where user was already absent from shop_members.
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
      const { data: remainingMembers, error: remErr } = await adminClient
        .from("shop_members")
        .select("user_id")
        .eq("shop_id", shopId)
        .limit(1);

      if (remErr) {
        console.error("Failed to check remaining members for created shop", shopId, remErr);
        return json({ error: "Failed to verify shared shop members" }, 500);
      }

      if (!remainingMembers || remainingMembers.length === 0) {
        const { error: shopDelErr } = await adminClient
          .from("shops")
          .delete()
          .eq("id", shopId);
        if (shopDelErr) {
          console.error("Failed to delete orphaned shop", shopId, shopDelErr);
          return json({ error: "Failed to delete shop data" }, 500);
        }
        if (!deletedShopIds.includes(shopId)) {
          deletedShopIds.push(shopId);
        }
      } else {
        const nextOwnerId = String(remainingMembers[0].user_id);
        const { error: transferErr } = await adminClient
          .from("shops")
          .update({ created_by: nextOwnerId })
          .eq("id", shopId)
          .eq("created_by", userId);
        if (transferErr) {
          console.error("Failed to transfer orphaned shop ownership", shopId, transferErr);
          return json({ error: "Failed to transfer shared shop ownership" }, 500);
        }
      }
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
});

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}
