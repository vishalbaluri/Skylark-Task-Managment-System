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

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) return jsonResponse({ error: "Missing Authorization" }, 401);

    const admin = createAdminClient();
    const candidates = authHeader
      .split(",")
      .map((part) => part.trim().replace(/^Bearer\s+/i, ""))
      .filter(Boolean);
    const token =
      candidates.find((t) => t.startsWith("eyJ")) ??
      candidates[candidates.length - 1];
    const { data: userData, error: userErr } = await admin.auth.getUser(token);
    if (userErr || !userData.user) return jsonResponse({ error: "Invalid token" }, 401);

    const { appVersion = "1.0.0" } = await req.json().catch(() => ({}));
    const { error } = await admin
      .from("tv_devices")
      .update({ last_seen_at: new Date().toISOString(), app_version: String(appVersion) })
      .eq("profile_id", userData.user.id);

    if (error) return jsonResponse({ error: error.message }, 400);
    return jsonResponse({ ok: true });
  } catch (err) {
    return jsonResponse({ error: String(err) }, 500);
  }
});
