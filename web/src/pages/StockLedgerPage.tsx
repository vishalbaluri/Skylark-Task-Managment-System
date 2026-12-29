import { useEffect, useState } from "react";
import { Download, Search } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { exportToCsv, exportToExcel } from "../lib/exports";
import { StockLedgerRow } from "../lib/types";

export function StockLedgerPage() {
  const [rows, setRows] = useState<StockLedgerRow[]>([]);
  const [search, setSearch] = useState("");
  const [actionFilter, setActionFilter] = useState<"ALL" | "CREDIT" | "DEBIT">("ALL");

  useEffect(() => {
    const load = async () => {
      const { data } = await supabase
        .from("stock_ledger")
        .select("*, items(part_number, name, item_packages(name), item_units(code)), profiles(display_name)")
        .order("created_at", { ascending: false })
        .limit(500);
      setRows((data as StockLedgerRow[]) || []);
    };
    load();
  }, []);

  const filtered = rows.filter((r) => {
    const aOk = actionFilter === "ALL" || r.action === actionFilter;
    const q = search.trim().toLowerCase();
    const qOk =
      !q ||
      r.tx_number.toLowerCase().includes(q) ||
      (r.items?.part_number || "").toLowerCase().includes(q) ||
      (r.items?.name || "").toLowerCase().includes(q) ||
      r.source_type.toLowerCase().includes(q);
    return aOk && qOk;
  });

  const exportRows = () =>
    filtered.map((r) => ({
      Date: new Date(r.created_at).toLocaleString("en-IN"),
      "Tx Number": r.tx_number,
      "Part Number": r.items?.part_number || "",
      "Item Name": r.items?.name || "",
      Package: r.items?.item_packages?.name || "",
      Action: r.action,
      Source: r.source_type,
      Ref: r.source_ref,
      Qty: r.qty,
      Unit: r.items?.item_units?.code || "",
      "Balance After": r.balance_after,
      "Recorded By": r.profiles?.display_name || "",
    }));

  return (
    <AppLayout title="Stock Ledger (Immutable)">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative min-w-[240px]">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              className="input-base pl-9"
              placeholder="Search part no, tx no, source…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          {(["ALL", "CREDIT", "DEBIT"] as const).map((a) => (
            <button
              key={a}
              onClick={() => setActionFilter(a)}
              className={`rounded-lg px-3 py-2 text-xs font-semibold ${
                actionFilter === a ? "bg-brand-700 text-white" : "btn-secondary"
              }`}
            >
              {a}
            </button>
          ))}
        </div>
        <div className="flex gap-2">
          <button onClick={() => exportToCsv(exportRows(), "skylark_stock_ledger.csv")} className="btn-secondary">
            <Download className="h-4 w-4" /> CSV
          </button>
          <button onClick={() => exportToExcel(exportRows(), "Stock Ledger", "skylark_stock_ledger.xlsx")} className="btn-primary">
            <Download className="h-4 w-4" /> Excel
          </button>
        </div>
      </div>

      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Date & Time</th>
                <th className="px-4 py-3">Mfg Part Number</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Source</th>
                <th className="px-4 py-3">Doc No</th>
                <th className="px-4 py-3 text-right">Qty</th>
                <th className="px-4 py-3 text-right">Balance</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {filtered.map((r) => (
                <tr key={r.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 text-xs text-slate-500 whitespace-nowrap">
                    {new Date(r.created_at).toLocaleString("en-IN")}
                  </td>
                  <td className="px-4 py-2.5">
                    <p className="font-mono text-xs font-semibold">{r.items?.part_number || "—"}</p>
                    <p className="text-xs text-slate-500">
                      {r.items?.name} {r.items?.item_packages?.name ? `· ${r.items.item_packages.name}` : ""}
                    </p>
                  </td>
                  <td className="px-4 py-2.5">
                    <span
                      className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                        r.action === "CREDIT"
                          ? "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400"
                          : "bg-amber-500/15 text-amber-600 dark:text-amber-400"
                      }`}
                    >
                      {r.action}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-xs">{r.source_type}</td>
                  <td className="px-4 py-2.5 font-mono text-xs text-brand-700 dark:text-cyan-400">{r.tx_number}</td>
                  <td className="px-4 py-2.5 text-right font-semibold">
                    {r.action === "CREDIT" ? "+" : "-"}
                    {r.qty}
                  </td>
                  <td className="px-4 py-2.5 text-right font-bold">{r.balance_after}</td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                    No ledger movements yet. Record an Inward or Outward entry to populate automatically.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </AppLayout>
  );
}
