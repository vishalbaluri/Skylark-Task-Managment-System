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

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return jsonResponse({ error: "Method not allowed" }, 405);

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) return jsonResponse({ error: "Missing Authorization header" }, 401);

    const admin = createAdminClient();
    const candidates = authHeader
      .split(",")
      .map((part) => part.trim().replace(/^Bearer\s+/i, ""))
      .filter(Boolean);
    const token =
      candidates.find((t) => t.startsWith("eyJ")) ??
      candidates[candidates.length - 1];
    const { data: userData, error: userErr } = await admin.auth.getUser(token);
    if (userErr || !userData.user) return jsonResponse({ error: "Invalid session. Please sign in again." }, 401);

    const body = await req.json().catch(() => ({}));
    const newEmail = String(body.email ?? "").trim().toLowerCase();
    if (!EMAIL_REGEX.test(newEmail)) {
      return jsonResponse({ error: "Please enter a valid email address." }, 400);
    }

    const userId = userData.user.id;
    const { data: profile, error: profFetchErr } = await admin
      .from("profiles")
      .select("id, email, is_active")
      .eq("id", userId)
      .single();

    if (profFetchErr || !profile || !profile.is_active) {
      return jsonResponse({ error: "Active profile not found." }, 403);
    }
    if (profile.email === newEmail) {
      return jsonResponse({ error: "Enter a different email address." }, 400);
    }

    // Update Auth email immediately using Admin API (avoids Supabase Free Tier SMTP rate limits)
    const { error: authUpdateErr } = await admin.auth.admin.updateUserById(userId, {
      email: newEmail,
      email_confirm: true,
    });
    if (authUpdateErr) {
      const msg = authUpdateErr.message ?? "Failed to update email";
      const isDuplicate = msg.toLowerCase().includes("already") || msg.toLowerCase().includes("exists");
      return jsonResponse(
        { error: isDuplicate ? "This email is already in use by another account." : msg },
        isDuplicate ? 409 : 400,
      );
    }

    const { error: profUpdateErr } = await admin
      .from("profiles")
      .update({ email: newEmail })
      .eq("id", userId);

    if (profUpdateErr) {
      return jsonResponse({ error: profUpdateErr.message }, 400);
    }

    return jsonResponse({ ok: true, email: newEmail }, 200);
  } catch (err) {
    return jsonResponse({ error: String(err) }, 500);
  }
});
