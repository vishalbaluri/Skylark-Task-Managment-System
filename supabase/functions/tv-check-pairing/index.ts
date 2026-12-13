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
    const { code } = await req.json();
    if (!code || !/^\d{6}$/.test(String(code))) {
      return jsonResponse({ error: "Valid 6-digit code required" }, 400);
    }

    const admin = createAdminClient();
    const { data, error } = await admin
      .from("tv_pairing_codes")
      .select("*")
      .eq("code", String(code))
      .single();

    if (error || !data) return jsonResponse({ status: "EXPIRED" });
    if (new Date(data.expires_at).getTime() < Date.now() && data.status === "PENDING") {
      await admin.from("tv_pairing_codes").update({ status: "EXPIRED" }).eq("code", code);
      return jsonResponse({ status: "EXPIRED" });
    }

    if (data.status === "APPROVED" && data.paired_email && data.paired_password_once) {
      await admin
        .from("tv_pairing_codes")
        .update({ status: "CONSUMED", paired_password_once: null })
        .eq("code", code);

      return jsonResponse({
        status: "APPROVED",
        email: data.paired_email,
        password: data.paired_password_once,
      });
    }

    return jsonResponse({ status: data.status });
  } catch (err) {
    return jsonResponse({ error: String(err) }, 500);
  }
});
