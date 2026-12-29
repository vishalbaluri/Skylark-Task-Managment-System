import { supabase } from "./supabase";

export type UploadPurpose = "avatar" | "item_image" | "design_file" | "invoice" | "pod";

export async function uploadFileToR2(file: File, purpose: UploadPurpose): Promise<string> {
  const contentType = file.type || "application/octet-stream";

  const { data: sessionData } = await supabase.auth.getSession();
  const token = sessionData.session?.access_token;
  if (!token) throw new Error("Not authenticated");

  const { data, error } = await supabase.functions.invoke("create-upload-url", {
    body: { purpose, contentType },
    headers: { Authorization: `Bearer ${token}` },
  });

  if (error || !data?.uploadUrl || !data?.publicUrl) {
    throw new Error(error?.message || data?.error || "Could not get upload URL");
  }

  const putRes = await fetch(data.uploadUrl as string, {
    method: "PUT",
    headers: { "Content-Type": contentType },
    body: file,
  });

  if (!putRes.ok) {
    const errText = await putRes.text().catch(() => "");
    throw new Error(`Upload failed (HTTP ${putRes.status}): ${errText}`);
  }

  return data.publicUrl as string;
}
