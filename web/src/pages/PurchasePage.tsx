import { FormEvent, useEffect, useState } from "react";
import { Plus, Check, ShoppingCart, PackageCheck, X } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { Item, Party, PurchaseIndent, PurchaseOrder, PurchaseOrderItem } from "../lib/types";

export function PurchasePage() {
  const [tab, setTab] = useState<"indents" | "pos">("indents");
  const [items, setItems] = useState<Item[]>([]);
  const [suppliers, setSuppliers] = useState<Party[]>([]);
  const [indents, setIndents] = useState<PurchaseIndent[]>([]);
  const [pos, setPos] = useState<PurchaseOrder[]>([]);

  // New indent form
  const [indItemId, setIndItemId] = useState("");
  const [indQty, setIndQty] = useState("1");
  const [indPurpose, setIndPurpose] = useState("");

  // Convert to PO cart
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [poSupplierId, setPoSupplierId] = useState("");
  const [poExpectedDate, setPoExpectedDate] = useState("");

  // Partial Receive Modal
  const [receivePo, setReceivePo] = useState<PurchaseOrder | null>(null);
  const [poLines, setPoLines] = useState<PurchaseOrderItem[]>([]);
  const [receiveQtyMap, setReceiveQtyMap] = useState<Record<string, string>>({});
  const [invoiceNo, setInvoiceNo] = useState("");

  const [msg, setMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadAll = async () => {
    const [iRes, sRes, inRes, poRes] = await Promise.all([
      supabase.from("items").select("*, item_units(code)").eq("is_active", true).order("part_number"),
      supabase.from("parties").select("*").in("party_type", ["supplier", "both"]).order("company_name"),
      supabase.from("purchase_indents").select("*, items(part_number, name, unit_cost, item_units(code)), profiles(display_name)").order("created_at", { ascending: false }).limit(200),
      supabase.from("purchase_orders").select("*, parties(company_name)").order("created_at", { ascending: false }).limit(200),
    ]);
    setItems((iRes.data as Item[]) || []);
    setSuppliers((sRes.data as Party[]) || []);
    setIndents((inRes.data as PurchaseIndent[]) || []);
    setPos((poRes.data as PurchaseOrder[]) || []);
  };

  useEffect(() => {
    loadAll();
  }, []);

  const createIndent = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    const { data: num, error: nErr } = await supabase.rpc("next_doc_number", { p_prefix: "IND" });
    if (nErr) return setError(nErr.message);
    const { error: err } = await supabase.from("purchase_indents").insert({
      indent_number: num,
      item_id: indItemId,
      qty: Number(indQty) || 1,
      purpose: indPurpose.trim(),
      status: "PENDING",
    });
    if (err) return setError(err.message);
    setIndItemId("");
    setIndQty("1");
    setIndPurpose("");
    setMsg(`Created indent ${num}`);
    await loadAll();
  };

  const setIndentStatus = async (id: string, status: "APPROVED" | "REJECTED") => {
    await supabase.from("purchase_indents").update({ status }).eq("id", id);
    await loadAll();
  };

  const convertToPo = async () => {
    if (!poSupplierId) return setError("Select a supplier first.");
    if (selectedIds.length === 0) return setError("Select at least one approved indent.");
    setError(null);
    setMsg(null);

    const { data: poNum, error: nErr } = await supabase.rpc("next_doc_number", { p_prefix: "PO" });
    if (nErr) return setError(nErr.message);

    const { data: po, error: poErr } = await supabase
      .from("purchase_orders")
      .insert({
        po_number: poNum,
        supplier_id: poSupplierId,
        expected_date: poExpectedDate || null,
        status: "ORDERED",
      })
      .select()
      .single();
    if (poErr || !po) return setError(poErr?.message || "Failed to create PO");

    const chosen = indents.filter((x) => selectedIds.includes(x.id));
    await supabase.from("purchase_order_items").insert(
      chosen.map((ind) => ({
        po_id: po.id,
        item_id: ind.item_id,
        indent_id: ind.id,
        ordered_qty: ind.qty,
        received_qty: 0,
        unit_cost: ind.items?.unit_cost || 0,
      })),
    );
    await supabase.from("purchase_indents").update({ status: "ORDERED" }).in("id", selectedIds);
    setSelectedIds([]);
    setPoSupplierId("");
    setPoExpectedDate("");
    setMsg(`Created Purchase Order ${poNum} from ${chosen.length} indent(s).`);
    setTab("pos");
    await loadAll();
  };

  const openReceive = async (po: PurchaseOrder) => {
    setReceivePo(po);
    setInvoiceNo("");
    const { data } = await supabase
      .from("purchase_order_items")
      .select("*, items(part_number, name, item_units(code))")
      .eq("po_id", po.id);
    const list = (data as PurchaseOrderItem[]) || [];
    setPoLines(list);
    const init: Record<string, string> = {};
    for (const l of list) {
      const rem = Math.max(0, Number(l.ordered_qty) - Number(l.received_qty));
      init[l.id] = String(rem);
    }
    setReceiveQtyMap(init);
  };

  const submitReceive = async () => {
    if (!receivePo) return;
    setError(null);
    const linesToReceive = poLines
      .map((l) => ({ line: l, qty: Number(receiveQtyMap[l.id] || 0) }))
      .filter((x) => x.qty > 0);
    if (linesToReceive.length === 0) return setError("Enter receive quantity > 0 for at least one line.");

    const { data: txRes, error: rpcErr } = await supabase.rpc("record_stock_movement", {
      p_tx_type: "INWARD",
      p_source_type: "PO",
      p_source_ref: receivePo.po_number,
      p_party_id: receivePo.supplier_id,
      p_invoice_no: invoiceNo.trim(),
      p_po_number: receivePo.po_number,
      p_shipping_address: "",
      p_receiver_name: "",
      p_notes: `Received against ${receivePo.po_number}`,
      p_document_url: null,
      p_tx_date: new Date().toISOString().slice(0, 10),
      p_lines: linesToReceive.map((x) => ({
        item_id: x.line.item_id,
        qty: x.qty,
        unit_cost: x.line.unit_cost,
        remarks: receivePo.po_number,
      })),
      p_create_dc: false,
    });
    if (rpcErr) return setError(rpcErr.message);

    // Update received_qty per line
    let allDone = true;
    for (const l of poLines) {
      const added = Number(receiveQtyMap[l.id] || 0);
      const newRec = Number(l.received_qty) + Math.max(0, added);
      if (newRec < Number(l.ordered_qty)) allDone = false;
      if (added > 0) {
        await supabase.from("purchase_order_items").update({ received_qty: newRec }).eq("id", l.id);
      }
    }
    await supabase
      .from("purchase_orders")
      .update({ status: allDone ? "COMPLETED" : "PARTIAL_RECEIVED" })
      .eq("id", receivePo.id);

    setReceivePo(null);
    setMsg(`Received stock (${(txRes as any)?.tx_number}) & updated PO ${receivePo.po_number}.`);
    await loadAll();
  };

  return (
    <AppLayout title="Purchase Management (Indents → POs)">
      <div className="mb-4 flex flex-wrap gap-2">
        <button onClick={() => setTab("indents")} className={tab === "indents" ? "btn-primary" : "btn-secondary"}>
          Purchase Indents ({indents.filter((x) => x.status === "PENDING" || x.status === "APPROVED").length})
        </button>
        <button onClick={() => setTab("pos")} className={tab === "pos" ? "btn-primary" : "btn-secondary"}>
          Purchase Orders ({pos.length})
        </button>
      </div>

      {error && <div className="mb-4 rounded-lg bg-red-500/10 px-4 py-2 text-xs text-red-400">{error}</div>}
      {msg && <div className="mb-4 rounded-lg bg-emerald-500/10 px-4 py-2 text-xs text-emerald-500">{msg}</div>}

      {tab === "indents" ? (
        <div className="space-y-4">
          <form onSubmit={createIndent} className="card grid gap-2 p-4 sm:grid-cols-12">
            <div className="sm:col-span-5">
              <select required className="input-base" value={indItemId} onChange={(e) => setIndItemId(e.target.value)}>
                <option value="">— Select Item to Request —</option>
                {items.map((i) => <option key={i.id} value={i.id}>{i.part_number} — {i.name}</option>)}
              </select>
            </div>
            <div className="sm:col-span-2">
              <input type="number" step="0.001" min="0.001" required className="input-base" placeholder="Qty" value={indQty} onChange={(e) => setIndQty(e.target.value)} />
            </div>
            <div className="sm:col-span-3">
              <input className="input-base" placeholder="Purpose / Project" value={indPurpose} onChange={(e) => setIndPurpose(e.target.value)} />
            </div>
            <div className="sm:col-span-2">
              <button type="submit" className="btn-primary w-full"><Plus className="h-4 w-4" /> Indent</button>
            </div>
          </form>

          {selectedIds.length > 0 && (
            <div className="card flex flex-wrap items-center gap-3 border-cyan-500/50 bg-cyan-500/10 p-4">
              <ShoppingCart className="h-5 w-5 text-cyan-500" />
              <span className="text-sm font-semibold">{selectedIds.length} approved indent(s) selected</span>
              <select className="input-base !w-56" value={poSupplierId} onChange={(e) => setPoSupplierId(e.target.value)}>
                <option value="">— Choose Supplier —</option>
                {suppliers.map((s) => <option key={s.id} value={s.id}>{s.company_name}</option>)}
              </select>
              <input type="date" className="input-base !w-44" value={poExpectedDate} onChange={(e) => setPoExpectedDate(e.target.value)} />
              <button onClick={convertToPo} className="btn-primary">Create Purchase Order</button>
            </div>
          )}

          <div className="card overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3 w-10"></th>
                  <th className="px-4 py-3">Indent No</th>
                  <th className="px-4 py-3">Item</th>
                  <th className="px-4 py-3 text-right">Qty</th>
                  <th className="px-4 py-3">Purpose</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                {indents.map((ind) => (
                  <tr key={ind.id}>
                    <td className="px-4 py-2.5">
                      {ind.status === "APPROVED" && (
                        <input
                          type="checkbox"
                          checked={selectedIds.includes(ind.id)}
                          onChange={(e) =>
                            setSelectedIds((prev) =>
                              e.target.checked ? [...prev, ind.id] : prev.filter((x) => x !== ind.id),
                            )
                          }
                        />
                      )}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs font-semibold">{ind.indent_number}</td>
                    <td className="px-4 py-2.5 text-xs">
                      <p className="font-mono font-semibold">{ind.items?.part_number}</p>
                      <p className="text-slate-500">{ind.items?.name}</p>
                    </td>
                    <td className="px-4 py-2.5 text-right font-bold">{ind.qty} {ind.items?.item_units?.code || ""}</td>
                    <td className="px-4 py-2.5 text-xs text-slate-500">{ind.purpose || "—"}</td>
                    <td className="px-4 py-2.5 text-xs font-semibold">{ind.status}</td>
                    <td className="px-4 py-2.5 text-right">
                      {ind.status === "PENDING" && (
                        <div className="inline-flex gap-1.5">
                          <button onClick={() => setIndentStatus(ind.id, "APPROVED")} className="btn-primary !py-1 !px-2.5 !text-xs">
                            <Check className="h-3.5 w-3.5" /> Approve
                          </button>
                          <button onClick={() => setIndentStatus(ind.id, "REJECTED")} className="btn-secondary !py-1 !px-2.5 !text-xs">
                            Reject
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
                {indents.length === 0 && (
                  <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-500">No purchase indents yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        <div className="card overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">PO No</th>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3">Supplier</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {pos.map((po) => (
                <tr key={po.id}>
                  <td className="px-4 py-2.5 font-mono text-xs font-bold text-brand-700 dark:text-cyan-400">{po.po_number}</td>
                  <td className="px-4 py-2.5 text-xs">{po.po_date}</td>
                  <td className="px-4 py-2.5 font-medium">{po.parties?.company_name || "—"}</td>
                  <td className="px-4 py-2.5">
                    <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                      po.status === "COMPLETED" ? "bg-emerald-500/15 text-emerald-500" :
                      po.status === "PARTIAL_RECEIVED" ? "bg-amber-500/15 text-amber-500" : "bg-blue-500/15 text-blue-500"
                    }`}>
                      {po.status}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    {po.status !== "COMPLETED" && po.status !== "CANCELLED" && (
                      <button onClick={() => openReceive(po)} className="btn-primary !py-1.5 !px-3 !text-xs">
                        <PackageCheck className="h-3.5 w-3.5" /> Receive Stock
                      </button>
                    )}
                  </td>
                </tr>
              ))}
              {pos.length === 0 && (
                <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-500">No purchase orders yet. Approve indents to convert them into a PO.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      {receivePo && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="card w-full max-w-2xl p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-bold">Receive Against {receivePo.po_number}</h2>
              <button onClick={() => setReceivePo(null)}><X className="h-5 w-5" /></button>
            </div>
            <input className="input-base" placeholder="Supplier Invoice No" value={invoiceNo} onChange={(e) => setInvoiceNo(e.target.value)} />
            <div className="divide-y divide-slate-200 dark:divide-slate-800">
              {poLines.map((l) => (
                <div key={l.id} className="flex items-center justify-between gap-4 py-2 text-xs">
                  <div>
                    <p className="font-mono font-semibold">{l.items?.part_number}</p>
                    <p className="text-slate-500">{l.items?.name} · Ordered: {l.ordered_qty} · Received: {l.received_qty}</p>
                  </div>
                  <input
                    type="number"
                    step="0.001"
                    min="0"
                    className="input-base !w-28"
                    value={receiveQtyMap[l.id] || "0"}
                    onChange={(e) => setReceiveQtyMap({ ...receiveQtyMap, [l.id]: e.target.value })}
                  />
                </div>
              ))}
            </div>
            <div className="flex justify-end gap-2">
              <button onClick={() => setReceivePo(null)} className="btn-secondary">Cancel</button>
              <button onClick={submitReceive} className="btn-primary">Save Inward & Credit Stock</button>
            </div>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
