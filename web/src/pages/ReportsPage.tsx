import { useState } from "react";
import { Download, FileSpreadsheet } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { exportToExcel } from "../lib/exports";

export function ReportsPage() {
  const [busy, setBusy] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  const run = async (key: string, fn: () => Promise<void>) => {
    setBusy(key);
    setMsg(null);
    try {
      await fn();
      setMsg(`Downloaded ${key} report successfully.`);
    } catch (err) {
      setMsg(`Error: ${err instanceof Error ? err.message : String(err)}`);
    } finally {
      setBusy(null);
    }
  };

  const today = new Date().toISOString().slice(0, 10);

  return (
    <AppLayout title="Reports & Excel Exports">
      {msg && (
        <div className="mb-4 rounded-lg border border-cyan-500/40 bg-cyan-500/10 px-4 py-2.5 text-sm text-cyan-700 dark:text-cyan-300">
          {msg}
        </div>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <ReportCard
          title="Current Stock Report"
          description="All active items with bin locations, current balance, min alerts & valuation."
          busy={busy === "stock"}
          onClick={() =>
            run("stock", async () => {
              const { data } = await supabase
                .from("items")
                .select("*, item_categories(name), item_units(code), item_packages(name)")
                .order("part_number")
                .limit(2000);
              exportToExcel(
                (data || []).map((i: any) => ({
                  "Part Number": i.part_number,
                  Name: i.name,
                  Category: i.item_categories?.name || "",
                  Package: i.item_packages?.name || "",
                  Bin: i.store_location,
                  "Current Stock": i.current_stock,
                  Unit: i.item_units?.code || "",
                  "Min Alert": i.min_stock_alert,
                  "Unit Cost": i.unit_cost,
                  Value: Number(i.current_stock) * Number(i.unit_cost || 0),
                })),
                "Stock",
                `skylark_stock_report_${today}.xlsx`,
              );
            })
          }
        />

        <ReportCard
          title="Inward Log Report"
          description="All incoming goods receipts with supplier, invoice no, PO no & dates."
          busy={busy === "inward"}
          onClick={() =>
            run("inward", async () => {
              const { data } = await supabase
                .from("stock_transactions")
                .select("*, parties(company_name)")
                .eq("tx_type", "INWARD")
                .order("tx_date", { ascending: false })
                .limit(2000);
              exportToExcel(
                (data || []).map((t: any) => ({
                  "Tx No": t.tx_number,
                  Date: t.tx_date,
                  Source: t.source_type,
                  Supplier: t.parties?.company_name || "",
                  "PO Number": t.po_number,
                  "Invoice No": t.invoice_no,
                  Notes: t.notes,
                })),
                "Inward",
                `skylark_inward_report_${today}.xlsx`,
              );
            })
          }
        />

        <ReportCard
          title="Outward / Dispatch Report"
          description="All outgoing dispatches, Delivery Challans, customers & PO references."
          busy={busy === "outward"}
          onClick={() =>
            run("outward", async () => {
              const { data } = await supabase
                .from("stock_transactions")
                .select("*, parties(company_name)")
                .eq("tx_type", "OUTWARD")
                .order("tx_date", { ascending: false })
                .limit(2000);
              exportToExcel(
                (data || []).map((t: any) => ({
                  "DC / Tx No": t.tx_number,
                  Date: t.tx_date,
                  Source: t.source_type,
                  Customer: t.parties?.company_name || "",
                  "PO Number": t.po_number,
                  Receiver: t.receiver_name,
                  Notes: t.notes,
                })),
                "Outward",
                `skylark_outward_report_${today}.xlsx`,
              );
            })
          }
        />

        <ReportCard
          title="Audit Logs Export"
          description="Complete action history across inventory, users, tasks & TV devices."
          busy={busy === "audit"}
          onClick={() =>
            run("audit", async () => {
              const { data } = await supabase
                .from("audit_logs")
                .select("*")
                .order("created_at", { ascending: false })
                .limit(2000);
              exportToExcel(
                (data || []).map((a: any) => ({
                  Timestamp: new Date(a.created_at).toLocaleString("en-IN"),
                  Actor: a.actor_name,
                  Action: a.action,
                  Entity: a.entity_table,
                  "Entity ID": a.entity_id,
                  "Old Data": a.old_data ? JSON.stringify(a.old_data) : "",
                  "New Data": a.new_data ? JSON.stringify(a.new_data) : "",
                })),
                "Audit Logs",
                `skylark_audit_logs_${today}.xlsx`,
              );
            })
          }
        />

        <ReportCard
          title="Tasks Report (Skylark Tasks)"
          description="All active & completed employee tasks synced from Android mobile & TV."
          busy={busy === "tasks"}
          onClick={() =>
            run("tasks", async () => {
              const { data } = await supabase
                .from("tv_display_tasks")
                .select("*")
                .order("date_key", { ascending: false })
                .limit(2000);
              exportToExcel(
                (data || []).map((t: any) => ({
                  Title: t.title,
                  Employee: t.assignee_name || "",
                  Designation: t.assignee_designation || "",
                  Category: t.category_name || "",
                  Priority: t.priority,
                  Status: t.status,
                  Date: t.date_key,
                })),
                "Tasks",
                `skylark_tasks_${today}.xlsx`,
              );
            })
          }
        />
      </div>
    </AppLayout>
  );
}

function ReportCard({
  title,
  description,
  busy,
  onClick,
}: {
  title: string;
  description: string;
  busy: boolean;
  onClick: () => void;
}) {
  return (
    <div className="card flex flex-col justify-between p-5">
      <div>
        <FileSpreadsheet className="mb-3 h-7 w-7 text-emerald-500" />
        <h3 className="text-base font-bold text-slate-900 dark:text-white">{title}</h3>
        <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">{description}</p>
      </div>
      <button onClick={onClick} disabled={busy} className="btn-primary mt-4">
        <Download className="h-4 w-4" /> {busy ? "Preparing…" : "Download Excel (.xlsx)"}
      </button>
    </div>
  );
}
