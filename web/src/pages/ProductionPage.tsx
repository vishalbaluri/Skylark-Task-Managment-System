import { FormEvent, useEffect, useState } from "react";
import { Plus, CheckCircle2, AlertCircle, Factory } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { Bom, BomItem, JobCard } from "../lib/types";

export function ProductionPage() {
  const [tab, setTab] = useState<"availability" | "jobcards">("availability");
  const [boms, setBoms] = useState<Bom[]>([]);
  const [jcs, setJcs] = useState<JobCard[]>([]);

  // Availability check state
  const [checkBomId, setCheckBomId] = useState("");
  const [checkQty, setCheckQty] = useState("10");
  const [checkRows, setCheckRows] = useState<BomItem[]>([]);

  // New Job Card state
  const [jcBomId, setJcBomId] = useState("");
  const [jcQty, setJcQty] = useState("10");
  const [jcExec, setJcExec] = useState<"IN_HOUSE" | "OUTSOURCED">("IN_HOUSE");
  const [jcTargetDate, setJcTargetDate] = useState("");

  const [msg, setMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadAll = async () => {
    const [bRes, jRes] = await Promise.all([
      supabase.from("boms").select("*, items(id, part_number, name, image_url, current_stock, item_units(code))").order("updated_at", { ascending: false }),
      supabase.from("job_cards").select("*, items(part_number, name, item_units(code)), parties(company_name)").order("created_at", { ascending: false }).limit(200),
    ]);
    setBoms((bRes.data as Bom[]) || []);
    setJcs((jRes.data as JobCard[]) || []);
  };

  useEffect(() => {
    loadAll();
  }, []);

  const runCheck = async (bomId: string) => {
    setCheckBomId(bomId);
    if (!bomId) return setCheckRows([]);
    const { data } = await supabase
      .from("bom_items")
      .select("*, items(id, part_number, name, manufacturer, current_stock, item_categories(name), item_packages(name), item_units(code))")
      .eq("bom_id", bomId);
    setCheckRows((data as BomItem[]) || []);
  };

  const quickIndent = async (itemId: string, shortage: number, partNo: string) => {
    setError(null);
    const { data: num, error: nErr } = await supabase.rpc("next_doc_number", { p_prefix: "IND" });
    if (nErr) return setError(nErr.message);
    const { error: err } = await supabase.from("purchase_indents").insert({
      indent_number: num,
      item_id: itemId,
      qty: shortage,
      purpose: `Shortage for ${partNo} build (${checkQty} pcs)`,
      status: "PENDING",
    });
    if (err) return setError(err.message);
    setMsg(`Created Purchase Indent ${num} for ${shortage} pcs of ${partNo}.`);
  };

  const createJobCard = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const bom = boms.find((b) => b.id === jcBomId);
    if (!bom) return;
    const { data: num, error: nErr } = await supabase.rpc("next_doc_number", { p_prefix: "JC" });
    if (nErr) return setError(nErr.message);

    const { error: err } = await supabase.from("job_cards").insert({
      jc_number: num,
      bom_id: bom.id,
      assembly_item_id: bom.assembly_item_id,
      target_qty: Number(jcQty) || 1,
      execution_type: jcExec,
      target_date: jcTargetDate || null,
      status: "PLANNED",
    });
    if (err) return setError(err.message);
    setMsg(`Created Job Card ${num}.`);
    setJcBomId("");
    await loadAll();
  };

  const completeJobCard = async (jc: JobCard) => {
    setError(null);
    const { error: rpcErr } = await supabase.rpc("record_stock_movement", {
      p_tx_type: "INWARD",
      p_source_type: "JOB_CARD",
      p_source_ref: jc.jc_number,
      p_party_id: null,
      p_invoice_no: "",
      p_po_number: jc.jc_number,
      p_shipping_address: "",
      p_receiver_name: "",
      p_notes: `Finished goods submitted from ${jc.jc_number}`,
      p_document_url: null,
      p_tx_date: new Date().toISOString().slice(0, 10),
      p_lines: [{ item_id: jc.assembly_item_id, qty: jc.target_qty, unit_cost: 0, remarks: jc.jc_number }],
      p_create_dc: false,
    });
    if (rpcErr) return setError(rpcErr.message);
    await supabase.from("job_cards").update({ status: "COMPLETED", completed_qty: jc.target_qty }).eq("id", jc.id);
    setMsg(`Completed ${jc.jc_number} and credited ${jc.target_qty} finished units to Store!`);
    await loadAll();
  };

  const mult = Math.max(1, Number(checkQty) || 1);

  return (
    <AppLayout title="Production & Stock Availability">
      <div className="mb-4 flex gap-2">
        <button onClick={() => setTab("availability")} className={tab === "availability" ? "btn-primary" : "btn-secondary"}>
          BOM Availability Check
        </button>
        <button onClick={() => setTab("jobcards")} className={tab === "jobcards" ? "btn-primary" : "btn-secondary"}>
          Job Cards ({jcs.length})
        </button>
      </div>

      {error && <div className="mb-4 rounded-lg bg-red-500/10 px-4 py-2 text-xs text-red-400">{error}</div>}
      {msg && <div className="mb-4 rounded-lg bg-emerald-500/10 px-4 py-2 text-xs text-emerald-500">{msg}</div>}

      {tab === "availability" ? (
        <div className="space-y-4">
          <div className="card flex flex-wrap items-center gap-3 p-4">
            <select className="input-base !w-80" value={checkBomId} onChange={(e) => runCheck(e.target.value)}>
              <option value="">— Select Assembly BOM —</option>
              {boms.map((b) => <option key={b.id} value={b.id}>{b.items?.part_number} — {b.items?.name}</option>)}
            </select>
            <input
              type="number"
              min="1"
              className="input-base !w-36"
              placeholder="Build Qty"
              value={checkQty}
              onChange={(e) => setCheckQty(e.target.value)}
            />
            <span className="text-xs text-slate-500">units to build</span>
          </div>

          <div className="card overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3">Component</th>
                  <th className="px-4 py-3 text-right">Qty / Unit</th>
                  <th className="px-4 py-3 text-right">Required</th>
                  <th className="px-4 py-3 text-right">In Stock</th>
                  <th className="px-4 py-3 text-right">Status / Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                {checkRows.map((row) => {
                  const reqQty = Number(row.qty_per_unit) * mult;
                  const avail = Number(row.items?.current_stock ?? 0);
                  const short = Math.max(0, reqQty - avail);
                  return (
                    <tr key={row.id}>
                      <td className="px-4 py-2.5 text-xs">
                        <p className="font-mono font-semibold">{row.items?.part_number}</p>
                        <p className="text-slate-500">{row.items?.name}</p>
                      </td>
                      <td className="px-4 py-2.5 text-right">{row.qty_per_unit}</td>
                      <td className="px-4 py-2.5 text-right font-bold">{reqQty}</td>
                      <td className={`px-4 py-2.5 text-right font-bold ${short > 0 ? "text-red-500" : "text-emerald-500"}`}>
                        {avail}
                      </td>
                      <td className="px-4 py-2.5 text-right">
                        {short > 0 ? (
                          <button
                            onClick={() => quickIndent(row.component_item_id, short, row.items?.part_number || "")}
                            className="btn-primary !py-1 !px-2.5 !text-xs"
                          >
                            <AlertCircle className="h-3.5 w-3.5" /> + Indent ({short})
                          </button>
                        ) : (
                          <span className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-500">
                            <CheckCircle2 className="h-3.5 w-3.5" /> Available
                          </span>
                        )}
                      </td>
                    </tr>
                  );
                })}
                {checkRows.length === 0 && (
                  <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-500">Select a BOM above to check component availability.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        <div className="space-y-4">
          <form onSubmit={createJobCard} className="card grid gap-2 p-4 sm:grid-cols-12">
            <div className="sm:col-span-5">
              <select required className="input-base" value={jcBomId} onChange={(e) => setJcBomId(e.target.value)}>
                <option value="">— Select Assembly BOM —</option>
                {boms.map((b) => <option key={b.id} value={b.id}>{b.items?.part_number} — {b.items?.name}</option>)}
              </select>
            </div>
            <div className="sm:col-span-2">
              <input type="number" min="1" required className="input-base" placeholder="Qty" value={jcQty} onChange={(e) => setJcQty(e.target.value)} />
            </div>
            <div className="sm:col-span-2">
              <select className="input-base" value={jcExec} onChange={(e) => setJcExec(e.target.value as any)}>
                <option value="IN_HOUSE">In-House</option>
                <option value="OUTSOURCED">Outsourced</option>
              </select>
            </div>
            <div className="sm:col-span-2">
              <input type="date" className="input-base" value={jcTargetDate} onChange={(e) => setJcTargetDate(e.target.value)} />
            </div>
            <div className="sm:col-span-1">
              <button type="submit" className="btn-primary w-full !px-0"><Plus className="h-4 w-4" /></button>
            </div>
          </form>

          <div className="card overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3">Job Card</th>
                  <th className="px-4 py-3">Assembly</th>
                  <th className="px-4 py-3">Mode</th>
                  <th className="px-4 py-3 text-right">Target Qty</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                {jcs.map((jc) => (
                  <tr key={jc.id}>
                    <td className="px-4 py-2.5 font-mono text-xs font-bold text-brand-700 dark:text-cyan-400">{jc.jc_number}</td>
                    <td className="px-4 py-2.5 text-xs">
                      <p className="font-mono font-semibold">{jc.items?.part_number}</p>
                      <p className="text-slate-500">{jc.items?.name}</p>
                    </td>
                    <td className="px-4 py-2.5 text-xs">{jc.execution_type}</td>
                    <td className="px-4 py-2.5 text-right font-bold">{jc.target_qty}</td>
                    <td className="px-4 py-2.5 text-xs font-semibold">{jc.status}</td>
                    <td className="px-4 py-2.5 text-right">
                      {jc.status !== "COMPLETED" && (
                        <button onClick={() => completeJobCard(jc)} className="btn-primary !py-1 !px-2.5 !text-xs">
                          <Factory className="h-3.5 w-3.5" /> Submit Finished Goods
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
                {jcs.length === 0 && (
                  <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No job cards created yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
