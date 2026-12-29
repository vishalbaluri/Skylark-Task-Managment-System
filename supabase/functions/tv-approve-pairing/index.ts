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

async function requireActiveMember(req: Request) {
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

  if (
    profErr ||
    !profile ||
    !profile.is_active ||
    (profile.role !== "admin" && profile.role !== "user")
  ) {
    throw jsonResponse({ error: "Active employee or admin access required" }, 403);
  }
  return { admin, callerId: profile.id };
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  try {
    const { admin, callerId } = await requireActiveMember(req);
    const { code, name, location = "" } = await req.json();

    if (!code || !/^\d{6}$/.test(String(code)) || !name) {
      return jsonResponse({ error: "code and display name required" }, 400);
    }

    const { data: pairing, error: pairErr } = await admin
      .from("tv_pairing_codes")
      .select("*")
      .eq("code", String(code))
      .single();

    if (pairErr || !pairing || pairing.status !== "PENDING") {
      return jsonResponse({ error: "Pairing code not found or already used" }, 404);
    }
    if (new Date(pairing.expires_at).getTime() < Date.now()) {
      return jsonResponse({ error: "Pairing code expired" }, 410);
    }

    const slug = crypto.randomUUID().slice(0, 8);
    const email = `tv_${slug}@internal.skylarkembedded.com`;
    const password = crypto.randomUUID() + crypto.randomUUID();

    const { data: created, error: authErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
    });
    if (authErr || !created.user) {
      return jsonResponse({ error: authErr?.message ?? "Failed to create TV user" }, 500);
    }

    await admin.from("profiles").insert({
      id: created.user.id,
      email,
      display_name: String(name).trim().slice(0, 60),
      role: "tv",
      is_active: true,
    });

    const { data: device, error: devErr } = await admin
      .from("tv_devices")
      .insert({
        profile_id: created.user.id,
        name: String(name).trim().slice(0, 60),
        location: String(location).trim(),
        is_active: true,
        paired_by_id: callerId,
      })
      .select()
      .single();

    if (devErr) return jsonResponse({ error: devErr.message }, 500);

    await admin
      .from("tv_pairing_codes")
      .update({
        status: "APPROVED",
        tv_profile_id: created.user.id,
        paired_email: email,
        paired_password_once: password,
        approved_by_id: callerId,
      })
      .eq("code", String(code));

    return jsonResponse({ device }, 201);
  } catch (err) {
    if (err instanceof Response) return err;
    return jsonResponse({ error: String(err) }, 500);
  }
});
