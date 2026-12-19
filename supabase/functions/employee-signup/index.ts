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
    const body = await req.json().catch(() => ({}));
    const displayName = String(body.displayName ?? "").trim();
    const email = String(body.email ?? "").trim().toLowerCase();
    const password = String(body.password ?? "");
    const departmentRaw = body.department != null ? String(body.department).trim() : "";
    const department = departmentRaw.length > 0 ? departmentRaw : null;
    const designationRaw = body.designation != null ? String(body.designation).trim() : "";
    const designation = designationRaw.length > 0 ? designationRaw : null;

    if (displayName.length < 1 || displayName.length > 60) {
      return jsonResponse({ error: "Full name must be between 1 and 60 characters." }, 400);
    }
    if (!EMAIL_REGEX.test(email)) {
      return jsonResponse({ error: "Please enter a valid email address." }, 400);
    }
    if (password.length < 6) {
      return jsonResponse({ error: "Password must be at least 6 characters." }, 400);
    }

    const admin = createAdminClient();

    const { data: created, error: createErr } = await admin.auth.admin.createUser({
      email,
      password,
      email_confirm: true,
    });

    if (createErr || !created.user) {
      const msg = createErr?.message ?? "Failed to create account.";
      const isDuplicate = msg.toLowerCase().includes("already") || msg.toLowerCase().includes("exists");
      return jsonResponse(
        { error: isDuplicate ? "An account with this email already exists." : msg },
        isDuplicate ? 409 : 400,
      );
    }

    // Hardcode role = 'user' and is_active = true server-side (never trust client role).
    const { error: profErr } = await admin
      .from("profiles")
      .insert({
        id: created.user.id,
        email,
        display_name: displayName,
        role: "user",
        department,
        designation,
        avatar_color_hex: "#0E7490",
        is_active: true,
      });

    if (profErr) {
      await admin.auth.admin.deleteUser(created.user.id);
      return jsonResponse({ error: profErr.message }, 400);
    }

    return jsonResponse({ ok: true, email }, 201);
  } catch (err) {
    return jsonResponse({ error: String(err) }, 500);
  }
});
