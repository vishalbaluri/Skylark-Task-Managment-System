import { FormEvent, useEffect, useState } from "react";
import { Plus, Trash2, CheckCircle2, FileUp } from "lucide-react";
import { Link } from "react-router-dom";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { uploadFileToR2 } from "../lib/r2Upload";
import { Item, Party, StockTransaction } from "../lib/types";

interface Line {
  item_id: string;
  qty: string;
  unit_cost: string;
  remarks: string;
}

export function StockMovementPage({ mode }: { mode: "INWARD" | "OUTWARD" }) {
  const isInward = mode === "INWARD";
  const [items, setItems] = useState<Item[]>([]);
  const [parties, setParties] = useState<Party[]>([]);
  const [recent, setRecent] = useState<StockTransaction[]>([]);
  const [partyId, setPartyId] = useState("");
  const [sourceType, setSourceType] = useState(isInward ? "PO" : "DC");
  const [sourceRef, setSourceRef] = useState("");
  const [invoiceNo, setInvoiceNo] = useState("");
  const [poNumber, setPoNumber] = useState("");
  const [shippingAddress, setShippingAddress] = useState("");
  const [receiverName, setReceiverName] = useState("");
  const [txDate, setTxDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [notes, setNotes] = useState("");
  const [documentUrl, setDocumentUrl] = useState("");
  const [createDc, setCreateDc] = useState(!isInward);
  const [lines, setLines] = useState<Line[]>([{ item_id: "", qty: "1", unit_cost: "0", remarks: "" }]);
  const [uploading, setUploading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<{ tx_number: string; dc_id?: string | null } | null>(null);

  const loadAll = async () => {
    const [iRes, pRes, rRes] = await Promise.all([
      supabase.from("items").select("*, item_units(code)").eq("is_active", true).order("part_number"),
      supabase
        .from("parties")
        .select("*")
        .in("party_type", isInward ? ["supplier", "both"] : ["customer", "both"])
        .order("company_name"),
      supabase
        .from("stock_transactions")
        .select("*, parties(company_name)")
        .eq("tx_type", mode)
        .order("created_at", { ascending: false })
        .limit(20),
    ]);
    setItems((iRes.data as Item[]) || []);
    setParties((pRes.data as Party[]) || []);
    setRecent((rRes.data as StockTransaction[]) || []);
  };

  useEffect(() => {
    setSourceType(isInward ? "PO" : "DC");
    setCreateDc(!isInward);
    setSuccess(null);
    setError(null);
    loadAll();
  }, [mode]);

  const handlePartyChange = (id: string) => {
    setPartyId(id);
    if (!isInward) {
      const p = parties.find((x) => x.id === id);
      if (p) setShippingAddress(p.shipping_address || p.billing_address || "");
    }
  };

  const handleDocUpload = async (file: File) => {
    setUploading(true);
    setError(null);
    try {
      const url = await uploadFileToR2(file, isInward ? "invoice" : "pod");
      setDocumentUrl(url);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Upload failed");
    } finally {
      setUploading(false);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    const validLines = lines
      .filter((l) => l.item_id && Number(l.qty) > 0)
      .map((l) => ({
        item_id: l.item_id,
        qty: Number(l.qty),
        unit_cost: Number(l.unit_cost) || 0,
        remarks: l.remarks.trim(),
      }));

    if (validLines.length === 0) {
      setError("Please select at least one item with quantity > 0.");
      return;
    }

    setSubmitting(true);
    try {
      const { data, error: rpcErr } = await supabase.rpc("record_stock_movement", {
        p_tx_type: mode,
        p_source_type: sourceType,
        p_source_ref: sourceRef.trim(),
        p_party_id: partyId || null,
        p_invoice_no: invoiceNo.trim(),
        p_po_number: poNumber.trim(),
        p_shipping_address: shippingAddress.trim(),
        p_receiver_name: receiverName.trim(),
        p_notes: notes.trim(),
        p_document_url: documentUrl || null,
        p_tx_date: txDate,
        p_lines: validLines,
        p_create_dc: !isInward && createDc,
      });
      if (rpcErr) throw rpcErr;
      setSuccess(data as { tx_number: string; dc_id?: string | null });
      setLines([{ item_id: "", qty: "1", unit_cost: "0", remarks: "" }]);
      setInvoiceNo("");
      setPoNumber("");
      setSourceRef("");
      setNotes("");
      setDocumentUrl("");
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Transaction failed");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AppLayout title={isInward ? "Inward Products (Receive Stock)" : "Outward Products (Issue / Delivery Challan)"}>
      <div className="grid gap-6 lg:grid-cols-3">
        <form onSubmit={handleSubmit} className="card p-5 space-y-4 lg:col-span-2">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-medium">{isInward ? "Supplier" : "Customer"}</label>
              <select className="input-base" value={partyId} onChange={(e) => handlePartyChange(e.target.value)}>
                <option value="">— Select —</option>
                {parties.map((p) => <option key={p.id} value={p.id}>{p.company_name}</option>)}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Transaction Date</label>
              <input type="date" required className="input-base" value={txDate} onChange={(e) => setTxDate(e.target.value)} />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Source</label>
              <select className="input-base" value={sourceType} onChange={(e) => setSourceType(e.target.value)}>
                {isInward ? (
                  <>
                    <option value="PO">Purchase Order (GRN)</option>
                    <option value="JOB_CARD">Finished Goods (Job Card)</option>
                    <option value="RETURN">Customer Return</option>
                    <option value="MANUAL">Opening / Manual Receipt</option>
                  </>
                ) : (
                  <>
                    <option value="DC">Delivery Challan (Customer Dispatch)</option>
                    <option value="SALES_ORDER">Sales Order</option>
                    <option value="JOB_CARD">Issue to Job Card (Production)</option>
                    <option value="INDENT">Project Indent</option>
                  </>
                )}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">PO Number / Ref</label>
              <input className="input-base" value={poNumber} onChange={(e) => setPoNumber(e.target.value)} placeholder={isInward ? "e.g. PO-153" : "e.g. SAPO085/24-25"} />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">{isInward ? "Supplier Invoice No" : "Receiver Name"}</label>
              {isInward ? (
                <input className="input-base" value={invoiceNo} onChange={(e) => setInvoiceNo(e.target.value)} placeholder="e.g. INV-2026-881" />
              ) : (
                <input className="input-base" value={receiverName} onChange={(e) => setReceiverName(e.target.value)} placeholder="Receiver / Engineer" />
              )}
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-medium">
                <FileUp className="h-3.5 w-3.5" /> {isInward ? "Invoice Scan (R2)" : "Supporting Doc / POD (R2)"}
              </label>
              <input
                type="file"
                accept="image/*,application/pdf"
                onChange={(e) => e.target.files?.[0] && handleDocUpload(e.target.files[0])}
                className="block w-full text-xs text-slate-500 file:mr-2 file:rounded-lg file:border-0 file:bg-brand-700 file:px-3 file:py-1.5 file:text-xs file:text-white"
              />
              {uploading && <span className="text-xs text-cyan-500">Uploading…</span>}
              {documentUrl && <span className="text-xs text-emerald-500">Uploaded ✓</span>}
            </div>
            {!isInward && (
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-medium">Shipping Address (for DC)</label>
                <textarea rows={2} className="input-base" value={shippingAddress} onChange={(e) => setShippingAddress(e.target.value)} />
              </div>
            )}
          </div>

          {/* Item Lines */}
          <div className="space-y-2 border-t border-slate-200 pt-4 dark:border-slate-800">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Item Lines</h3>
              <button
                type="button"
                onClick={() => setLines([...lines, { item_id: "", qty: "1", unit_cost: "0", remarks: "" }])}
                className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700 hover:underline dark:text-cyan-400"
              >
                <Plus className="h-3.5 w-3.5" /> Add Row
              </button>
            </div>
            {lines.map((line, idx) => {
              const selected = items.find((x) => x.id === line.item_id);
              return (
                <div key={idx} className="grid gap-2 rounded-lg border border-slate-200 p-2.5 sm:grid-cols-12 dark:border-slate-800">
                  <div className="sm:col-span-6">
                    <select
                      required
                      className="input-base"
                      value={line.item_id}
                      onChange={(e) => {
                        const next = [...lines];
                        const it = items.find((x) => x.id === e.target.value);
                        next[idx] = { ...next[idx], item_id: e.target.value, unit_cost: String(it?.unit_cost ?? 0) };
                        setLines(next);
                      }}
                    >
                      <option value="">— Select Item —</option>
                      {items.map((it) => (
                        <option key={it.id} value={it.id}>
                          {it.part_number} — {it.name} (Stock: {it.current_stock} {it.item_units?.code || ""})
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="sm:col-span-2">
                    <input
                      type="number"
                      step="0.001"
                      min="0.001"
                      required
                      className="input-base"
                      placeholder="Qty"
                      value={line.qty}
                      onChange={(e) => {
                        const next = [...lines];
                        next[idx].qty = e.target.value;
                        setLines(next);
                      }}
                    />
                  </div>
                  <div className="sm:col-span-3">
                    <input
                      className="input-base"
                      placeholder={selected ? `Avail: ${selected.current_stock}` : "Remarks"}
                      value={line.remarks}
                      onChange={(e) => {
                        const next = [...lines];
                        next[idx].remarks = e.target.value;
                        setLines(next);
                      }}
                    />
                  </div>
                  <div className="flex items-center justify-end sm:col-span-1">
                    {lines.length > 1 && (
                      <button
                        type="button"
                        onClick={() => setLines(lines.filter((_, i) => i !== idx))}
                        className="rounded p-1.5 text-red-500 hover:bg-red-500/10"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          <div>
            <label className="mb-1 block text-xs font-medium">Notes</label>
            <input className="input-base" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </div>

          {!isInward && (
            <label className="flex items-center gap-2 text-xs font-medium">
              <input type="checkbox" checked={createDc} onChange={(e) => setCreateDc(e.target.checked)} className="rounded" />
              Auto-generate printable Delivery Challan (DC)
            </label>
          )}

          {error && <div className="rounded-lg bg-red-500/10 px-3 py-2 text-xs text-red-400">{error}</div>}
          {success && (
            <div className="flex items-center justify-between rounded-lg bg-emerald-500/10 px-3 py-2.5 text-xs text-emerald-500">
              <span className="flex items-center gap-2 font-semibold">
                <CheckCircle2 className="h-4 w-4" />
                Recorded {success.tx_number} & updated Stock Ledger atomically!
              </span>
              {success.dc_id && (
                <Link to="/challans" className="underline font-bold">
                  Open DC →
                </Link>
              )}
            </div>
          )}

          <button type="submit" disabled={submitting || uploading} className="btn-primary w-full sm:w-auto">
            {submitting ? "Recording…" : isInward ? "Save Inward & Credit Stock" : "Save Outward & Debit Stock"}
          </button>
        </form>

        {/* Recent History */}
        <div className="card p-5">
          <h3 className="mb-3 text-sm font-bold">Recent {isInward ? "Inward" : "Outward"} Entries</h3>
          <div className="space-y-2.5 max-h-[540px] overflow-y-auto">
            {recent.length === 0 ? (
              <p className="text-xs text-slate-500">No entries yet.</p>
            ) : (
              recent.map((tx) => (
                <div key={tx.id} className="rounded-lg border border-slate-200 p-3 text-xs dark:border-slate-800">
                  <div className="flex items-center justify-between font-semibold">
                    <span className="font-mono text-brand-700 dark:text-cyan-400">{tx.tx_number}</span>
                    <span className="text-slate-500">{tx.tx_date}</span>
                  </div>
                  <p className="mt-1 text-slate-700 dark:text-slate-300">{tx.parties?.company_name || tx.source_type}</p>
                  {tx.po_number && <p className="text-slate-500">PO: {tx.po_number}</p>}
                  {tx.invoice_no && <p className="text-slate-500">Inv: {tx.invoice_no}</p>}
                </div>
              ))
            )}
          </div>
        </div>
      </div>
    </AppLayout>
  );
}
