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

const IMAGE_TYPES: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
};

const DOC_TYPES: Record<string, string> = {
  ...IMAGE_TYPES,
  "application/pdf": "pdf",
  "application/zip": "zip",
  "application/x-zip-compressed": "zip",
  "application/octet-stream": "bin",
};

const PRESIGN_EXPIRES_SECONDS = 300; // 5 minutes

function encodeRfc3986(value: string): string {
  return encodeURIComponent(value).replace(
    /[!'()*]/g,
    (ch) => "%" + ch.charCodeAt(0).toString(16).toUpperCase(),
  );
}

function toHex(buffer: ArrayBuffer): string {
  return Array.from(new Uint8Array(buffer))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function hmacSha256(key: ArrayBuffer | Uint8Array, message: string): Promise<ArrayBuffer> {
  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    key,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  return crypto.subtle.sign("HMAC", cryptoKey, new TextEncoder().encode(message));
}

async function sha256Hex(message: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(message));
  return toHex(digest);
}

async function createPresignedPutUrl(params: {
  endpoint: string;
  bucket: string;
  objectKey: string;
  region: string;
  contentType: string;
  accessKeyId: string;
  secretAccessKey: string;
  expiresIn: number;
}): Promise<string> {
  const endpointUrl = new URL(params.endpoint.replace(/\/+$/, ""));
  if (endpointUrl.protocol !== "https:") {
    throw new Error("S3_ENDPOINT must use https://");
  }
  const host = endpointUrl.host;
  const canonicalUri =
    "/" + [params.bucket, ...params.objectKey.split("/")].map(encodeRfc3986).join("/");

  const now = new Date();
  const amzDate = now.toISOString().replace(/[:-]|\.\d{3}/g, ""); // YYYYMMDDTHHMMSSZ
  const dateStamp = amzDate.slice(0, 8); // YYYYMMDD
  const scope = `${dateStamp}/${params.region}/s3/aws4_request`;

  const queryParams: [string, string][] = [
    ["X-Amz-Algorithm", "AWS4-HMAC-SHA256"],
    ["X-Amz-Credential", `${params.accessKeyId}/${scope}`],
    ["X-Amz-Date", amzDate],
    ["X-Amz-Expires", String(params.expiresIn)],
    ["X-Amz-SignedHeaders", "content-type;host"],
  ];

  // AWS SigV4 requires strict ASCII code-point sorting
  const canonicalQuery = queryParams
    .sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0))
    .map(([k, v]) => `${encodeRfc3986(k)}=${encodeRfc3986(v)}`)
    .join("&");

  const canonicalHeaders = `content-type:${params.contentType}\nhost:${host}\n`;
  const signedHeaders = "content-type;host";
  const canonicalRequest = [
    "PUT",
    canonicalUri,
    canonicalQuery,
    canonicalHeaders,
    signedHeaders,
    "UNSIGNED-PAYLOAD",
  ].join("\n");

  const stringToSign = [
    "AWS4-HMAC-SHA256",
    amzDate,
    scope,
    await sha256Hex(canonicalRequest),
  ].join("\n");

  const kDate = await hmacSha256(new TextEncoder().encode(`AWS4${params.secretAccessKey}`), dateStamp);
  const kRegion = await hmacSha256(kDate, params.region);
  const kService = await hmacSha256(kRegion, "s3");
  const kSigning = await hmacSha256(kService, "aws4_request");
  const signature = toHex(await hmacSha256(kSigning, stringToSign));

  return `${endpointUrl.origin}${canonicalUri}?${canonicalQuery}&X-Amz-Signature=${signature}`;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return jsonResponse({ error: "Missing Authorization header" }, 401);
    }

    const admin = createAdminClient();
    const candidates = authHeader
      .split(",")
      .map((part) => part.trim().replace(/^Bearer\s+/i, ""))
      .filter(Boolean);
    const token =
      candidates.find((t) => t.startsWith("eyJ")) ??
      candidates[candidates.length - 1];
    const { data: userData, error: userErr } = await admin.auth.getUser(token);
    if (userErr || !userData.user) {
      console.error("create-upload-url auth error:", userErr?.message, "candidates:", candidates.length);
      return jsonResponse({ error: "Invalid token" }, 401);
    }

    // Require active admin or employee (blocks deactivated users & TV accounts)
    const { data: profile, error: profErr } = await admin
      .from("profiles")
      .select("id, role, is_active")
      .eq("id", userData.user.id)
      .single();

    if (profErr || !profile || !profile.is_active || (profile.role !== "admin" && profile.role !== "user")) {
      return jsonResponse({ error: "Active employee or admin access required" }, 403);
    }

    const endpoint = Deno.env.get("S3_ENDPOINT");
    const bucket = Deno.env.get("S3_BUCKET");
    const accessKeyId = Deno.env.get("S3_ACCESS_KEY_ID");
    const secretAccessKey = Deno.env.get("S3_SECRET_ACCESS_KEY");
    const publicBaseUrl = Deno.env.get("S3_PUBLIC_BASE_URL");
    const region = Deno.env.get("S3_REGION") ?? "auto";

    if (!endpoint || !bucket || !accessKeyId || !secretAccessKey || !publicBaseUrl) {
      return jsonResponse(
        { error: "External S3 storage is not configured on this project yet." },
        503,
      );
    }
    if (!publicBaseUrl.startsWith("https://")) {
      return jsonResponse({ error: "S3_PUBLIC_BASE_URL must use https://." }, 500);
    }

    const body = await req.json().catch(() => ({}));
    const purpose = typeof body?.purpose === "string" ? body.purpose : "avatar";
    const contentType = typeof body?.contentType === "string" ? body.contentType.toLowerCase().trim() : "image/jpeg";

    let objectKey: string;
    if (purpose === "avatar") {
      const ext = IMAGE_TYPES[contentType];
      if (!ext) {
        return jsonResponse({ error: "Unsupported avatar type. Allowed: image/jpeg, image/png, image/webp." }, 400);
      }
      objectKey = `avatars/${userData.user.id}.${ext}`;
    } else if (purpose === "item_image") {
      const ext = IMAGE_TYPES[contentType];
      if (!ext) {
        return jsonResponse({ error: "Unsupported image type. Allowed: image/jpeg, image/png, image/webp." }, 400);
      }
      objectKey = `items/${crypto.randomUUID()}.${ext}`;
    } else if (purpose === "design_file" || purpose === "invoice" || purpose === "pod") {
      const ext = DOC_TYPES[contentType];
      if (!ext) {
        return jsonResponse({ error: "Unsupported file type." }, 400);
      }
      const folder = purpose === "design_file" ? "designs" : purpose === "invoice" ? "invoices" : "pods";
      objectKey = `${folder}/${crypto.randomUUID()}.${ext}`;
    } else {
      return jsonResponse({ error: "Invalid upload purpose." }, 400);
    }

    const uploadUrl = await createPresignedPutUrl({
      endpoint,
      bucket,
      objectKey,
      region,
      contentType,
      accessKeyId,
      secretAccessKey,
      expiresIn: PRESIGN_EXPIRES_SECONDS,
    });

    const normalizedPublicBase = publicBaseUrl.replace(/\/+$/, "");
    const publicUrl = `${normalizedPublicBase}/${objectKey}?v=${Date.now()}`;

    return jsonResponse({
      method: "PUT",
      uploadUrl,
      publicUrl,
      objectKey,
      contentType,
      expiresIn: PRESIGN_EXPIRES_SECONDS,
    });
  } catch (err) {
    console.error("create-upload-url error:", err);
    return jsonResponse({ error: "Upload URL generation failed" }, 500);
  }
});
