import { useEffect, useState } from "react";
import { Printer, Upload, CheckCircle2, X } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { uploadFileToR2 } from "../lib/r2Upload";
import { COMPANY_BRANDING } from "../lib/branding";
import { DeliveryChallan, StockTxItem } from "../lib/types";

export function DeliveryChallansPage() {
  const [challans, setChallans] = useState<DeliveryChallan[]>([]);
  const [selected, setSelected] = useState<DeliveryChallan | null>(null);
  const [lines, setLines] = useState<StockTxItem[]>([]);
  const [uploading, setUploading] = useState(false);

  const load = async () => {
    const { data } = await supabase
      .from("delivery_challans")
      .select("*, parties(company_name, gst_number, phone, shipping_address, billing_address), profiles(display_name)")
      .order("created_at", { ascending: false })
      .limit(200);
    setChallans((data as DeliveryChallan[]) || []);
  };

  useEffect(() => {
    load();
  }, []);

  const openChallan = async (dc: DeliveryChallan) => {
    setSelected(dc);
    const { data } = await supabase
      .from("stock_tx_items")
      .select("*, items(part_number, name, hsn_code, item_units(code))")
      .eq("tx_id", dc.tx_id);
    setLines((data as StockTxItem[]) || []);
  };

  const uploadPod = async (dc: DeliveryChallan, file: File) => {
    setUploading(true);
    try {
      const url = await uploadFileToR2(file, "pod");
      await supabase
        .from("delivery_challans")
        .update({ pod_url: url, status: "DELIVERED" })
        .eq("id", dc.id);
      await load();
      if (selected?.id === dc.id) {
        setSelected({ ...dc, pod_url: url, status: "DELIVERED" });
      }
    } finally {
      setUploading(false);
    }
  };

  return (
    <AppLayout title="Delivery Challans (Printable DC)">
      <div className="no-print card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">DC No</th>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3">Customer</th>
                <th className="px-4 py-3">PO No</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">POD</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {challans.map((dc) => (
                <tr key={dc.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 font-mono text-xs font-bold text-brand-700 dark:text-cyan-400">{dc.dc_number}</td>
                  <td className="px-4 py-2.5 text-xs">{dc.issued_date}</td>
                  <td className="px-4 py-2.5 font-medium">{dc.parties?.company_name || "—"}</td>
                  <td className="px-4 py-2.5 text-xs text-slate-500">{dc.po_number || "—"}</td>
                  <td className="px-4 py-2.5">
                    <span
                      className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                        dc.status === "DELIVERED"
                          ? "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400"
                          : "bg-blue-500/15 text-blue-600 dark:text-blue-400"
                      }`}
                    >
                      {dc.status}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-xs">
                    {dc.pod_url ? (
                      <a href={dc.pod_url} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-emerald-500 underline">
                        <CheckCircle2 className="h-3.5 w-3.5" /> View POD
                      </a>
                    ) : (
                      <label className="inline-flex cursor-pointer items-center gap-1 text-cyan-500 hover:underline">
                        <Upload className="h-3.5 w-3.5" /> {uploading ? "…" : "Upload POD"}
                        <input
                          type="file"
                          className="hidden"
                          accept="image/*,application/pdf"
                          onChange={(e) => e.target.files?.[0] && uploadPod(dc, e.target.files[0])}
                        />
                      </label>
                    )}
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    <button onClick={() => openChallan(dc)} className="btn-secondary !py-1.5 !px-3 !text-xs">
                      <Printer className="h-3.5 w-3.5" /> Preview / Print
                    </button>
                  </td>
                </tr>
              ))}
              {challans.length === 0 && (
                <tr>
                  <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                    No Delivery Challans yet. Create an Outward entry with "Auto-generate DC" enabled.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Printable DC Modal */}
      {selected && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 print-area">
          <div className="max-h-[95vh] w-full max-w-3xl overflow-y-auto rounded-xl bg-white p-8 text-slate-900 shadow-2xl print-area">
            <div className="no-print mb-4 flex items-center justify-end gap-2">
              <button onClick={() => window.print()} className="btn-primary">
                <Printer className="h-4 w-4" /> Print / Save PDF
              </button>
              <button onClick={() => setSelected(null)} className="btn-secondary">
                <X className="h-4 w-4" /> Close
              </button>
            </div>

            {/* Branded DC Sheet */}
            <div className="border border-slate-300 p-6">
              <div className="flex items-start justify-between border-b border-slate-300 pb-4">
                <div className="flex items-center gap-3">
                  <img src={COMPANY_BRANDING.logoUrl} alt="Skylark" className="h-14 w-14 rounded-lg object-cover" />
                  <div>
                    <h2 className="text-lg font-extrabold tracking-tight text-slate-900">
                      {COMPANY_BRANDING.name.toUpperCase()}
                    </h2>
                    <p className="text-xs font-semibold text-cyan-700">DELIVERY CHALLAN (DC)</p>
                  </div>
                </div>
                <div className="max-w-xs text-right text-[11px] leading-relaxed text-slate-700">
                  <p className="font-semibold">Corporate Office</p>
                  <p>{COMPANY_BRANDING.address}</p>
                  <p>Ph: {COMPANY_BRANDING.phone}</p>
                  <p className="font-bold">GST No.: {COMPANY_BRANDING.gstNo}</p>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4 py-4 text-xs border-b border-slate-300">
                <div>
                  <p className="font-bold uppercase text-slate-500 mb-1">Shipping To</p>
                  <p className="text-sm font-bold text-slate-900">{selected.parties?.company_name || "—"}</p>
                  <p className="whitespace-pre-line text-slate-700">
                    {selected.shipping_address || selected.parties?.shipping_address || selected.parties?.billing_address || "—"}
                  </p>
                  {selected.parties?.phone && <p className="mt-1">Phone: {selected.parties.phone}</p>}
                  {selected.parties?.gst_number && <p>GST: {selected.parties.gst_number}</p>}
                </div>
                <div className="text-right space-y-1">
                  <p className="font-bold uppercase text-slate-500">DC Details</p>
                  <p><span className="font-semibold">D.C. No:</span> {selected.dc_number}</p>
                  <p><span className="font-semibold">Date:</span> {selected.issued_date}</p>
                  <p><span className="font-semibold">P.O. No:</span> {selected.po_number || "—"}</p>
                  <p><span className="font-semibold">Receiver:</span> {selected.receiver_name || "—"}</p>
                </div>
              </div>

              <table className="mt-4 w-full border-collapse border border-slate-300 text-xs">
                <thead>
                  <tr className="bg-slate-100">
                    <th className="border border-slate-300 px-3 py-2 text-left w-12">S.No</th>
                    <th className="border border-slate-300 px-3 py-2 text-left">Part No / Item</th>
                    <th className="border border-slate-300 px-3 py-2 text-left w-24">HSN</th>
                    <th className="border border-slate-300 px-3 py-2 text-right w-24">Qty</th>
                  </tr>
                </thead>
                <tbody>
                  {lines.map((l, idx) => (
                    <tr key={l.id}>
                      <td className="border border-slate-300 px-3 py-2">{idx + 1}</td>
                      <td className="border border-slate-300 px-3 py-2">
                        <p className="font-semibold">{l.items?.name || ""}</p>
                        <p className="font-mono text-[10px] text-slate-600">{l.items?.part_number || ""}</p>
                        {l.remarks && <p className="text-[10px] text-slate-500">{l.remarks}</p>}
                      </td>
                      <td className="border border-slate-300 px-3 py-2">{l.items?.hsn_code || "—"}</td>
                      <td className="border border-slate-300 px-3 py-2 text-right font-bold">
                        {l.qty} {l.items?.item_units?.code || ""}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>

              <div className="mt-14 grid grid-cols-2 gap-8 text-xs">
                <div>
                  <div className="w-48 border-t border-slate-400 pt-1 font-semibold">Receiver's Signature</div>
                  <p className="mt-1 text-slate-500">Name & Date</p>
                </div>
                <div className="text-right">
                  <div className="ml-auto w-56 border-t border-slate-400 pt-1 font-semibold">
                    For {COMPANY_BRANDING.name}
                  </div>
                  <p className="mt-1 text-slate-500">Issued By: {selected.profiles?.display_name || "Stores"}</p>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
