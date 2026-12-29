import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

function createAdminClient() {
  return createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
    { auth: { persistSession: false, autoRefreshToken: false } },
  );
}

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

async function requireAdmin(req: Request) {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader) throw jsonResponse({ error: "Missing Authorization header" }, 401);

  const admin = createAdminClient();
  const candidates = authHeader
    .split(",")
    .map((part) => part.trim().replace(/^Bearer\s+/i, ""))
    .filter(Boolean);
  const token =
    candidates.find((t) => t.startsWith("eyJ")) ??
    candidates[candidates.length - 1];
  const { data: userData, error: userErr } = await admin.auth.getUser(token);
  if (userErr || !userData.user) throw jsonResponse({ error: "Invalid token" }, 401);

  const { data: profile, error: profErr } = await admin
    .from("profiles")
    .select("id, role, is_active")
    .eq("id", userData.user.id)
    .single();

  if (profErr || !profile || profile.role !== "admin" || !profile.is_active) {
    throw jsonResponse({ error: "Admin access required" }, 403);
  }
  return { admin, callerId: profile.id };
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  try {
    const { admin } = await requireAdmin(req);
    const {
      email,
      password,
      displayName,
      role = "user",
      department = null,
      designation = null,
      avatarColorHex = "#0E7490",
    } = await req.json();

    if (!email || !password || !displayName || !["admin", "user"].includes(role)) {
      return jsonResponse({ error: "Invalid employee payload" }, 400);
    }

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email: String(email).trim().toLowerCase(),
      password: String(password),
      email_confirm: true,
    });
    if (createErr || !created.user) {
      return jsonResponse({ error: createErr?.message ?? "Failed to create Auth user" }, 400);
    }

    const { data: profile, error: profErr } = await admin
      .from("profiles")
      .insert({
        id: created.user.id,
        email: String(email).trim().toLowerCase(),
        display_name: String(displayName).trim(),
        role,
        department,
        designation: designation != null && String(designation).trim().length > 0 ? String(designation).trim() : null,
        avatar_color_hex: avatarColorHex,
        is_active: true,
      })
      .select()
      .single();

    if (profErr) {
      await admin.auth.admin.deleteUser(created.user.id);
      return jsonResponse({ error: profErr.message }, 400);
    }

    return jsonResponse({ profile }, 201);
  } catch (err) {
    if (err instanceof Response) return err;
    return jsonResponse({ error: String(err) }, 500);
  }
});
