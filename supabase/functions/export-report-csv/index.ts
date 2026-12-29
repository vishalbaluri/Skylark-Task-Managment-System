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

function csvCell(value: unknown): string {
  const s = value == null ? "" : String(value);
  if (s.includes(",") || s.includes('"') || s.includes("\n") || s.includes("\r")) {
    return `"${s.replaceAll('"', '""')}"`;
  }
  return s;
}

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  try {
    const { admin } = await requireAdmin(req);
    const body = await req.json().catch(() => ({}));
    const startDate = body.startDate ? String(body.startDate) : null;
    const endDate = body.endDate ? String(body.endDate) : null;
    const status = body.status ? String(body.status) : null;

    let query = admin
      .from("tv_display_tasks")
      .select("*")
      .eq("is_archived", false)
      .order("date_key", { ascending: false })
      .order("updated_at", { ascending: false });

    if (startDate) query = query.gte("date_key", startDate);
    if (endDate) query = query.lte("date_key", endDate);
    if (status) query = query.eq("status", status);

    const { data, error } = await query;
    if (error) return jsonResponse({ error: error.message }, 400);

    const headers = [
      "ID",
      "Title",
      "Description",
      "Status",
      "Priority",
      "Assignee",
      "Category",
      "Date",
      "Due At",
      "Completed At",
      "Updated At",
    ];
    const rows = (data ?? []).map((row) =>
      [
        row.id,
        row.title,
        row.description,
        row.status,
        row.priority,
        row.assignee_name,
        row.category_name ?? "",
        row.date_key,
        row.due_at ?? "",
        row.completed_at ?? "",
        row.updated_at ?? "",
      ]
        .map(csvCell)
        .join(","),
    );

    const csv = [headers.join(","), ...rows].join("\n");
    return new Response(csv, {
      status: 200,
      headers: {
        ...corsHeaders,
        "Content-Type": "text/csv; charset=utf-8",
        "Content-Disposition": 'attachment; filename="skylark-tasks-report.csv"',
      },
    });
  } catch (err) {
    if (err instanceof Response) return err;
    return jsonResponse({ error: String(err) }, 500);
  }
});
