import { useEffect, useState } from "react";
import { Info, Search, X } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { AuditLogRow } from "../lib/types";

export function AuditLogsPage() {
  const [logs, setLogs] = useState<AuditLogRow[]>([]);
  const [search, setSearch] = useState("");
  const [entityFilter, setEntityFilter] = useState("ALL");
  const [selected, setSelected] = useState<AuditLogRow | null>(null);

  useEffect(() => {
    const load = async () => {
      const { data } = await supabase
        .from("audit_logs")
        .select("*")
        .order("created_at", { ascending: false })
        .limit(500);
      setLogs((data as AuditLogRow[]) || []);
    };
    load();
  }, []);

  const entities = ["ALL", ...Array.from(new Set(logs.map((l) => l.entity_table)))];
  const filtered = logs.filter((l) => {
    const eOk = entityFilter === "ALL" || l.entity_table === entityFilter;
    const q = search.trim().toLowerCase();
    const qOk =
      !q ||
      l.actor_name.toLowerCase().includes(q) ||
      l.action.toLowerCase().includes(q) ||
      l.entity_table.toLowerCase().includes(q) ||
      l.entity_id.toLowerCase().includes(q);
    return eOk && qOk;
  });

  return (
    <AppLayout title="Audit Logs (Action History)">
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <div className="relative min-w-[220px] flex-1 max-w-sm">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input className="input-base pl-9" placeholder="Search user, action, entity…" value={search} onChange={(e) => setSearch(e.target.value)} />
        </div>
        <select className="input-base !w-auto" value={entityFilter} onChange={(e) => setEntityFilter(e.target.value)}>
          {entities.map((e) => <option key={e} value={e}>{e}</option>)}
        </select>
      </div>

      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3">User</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Entity</th>
                <th className="px-4 py-3">Old / New Preview</th>
                <th className="px-4 py-3 text-right">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {filtered.map((log) => (
                <tr key={log.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 text-xs text-slate-500 whitespace-nowrap">
                    {new Date(log.created_at).toLocaleString("en-IN")}
                  </td>
                  <td className="px-4 py-2.5 font-medium">{log.actor_name}</td>
                  <td className="px-4 py-2.5">
                    <span
                      className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                        log.action === "CREATE"
                          ? "bg-emerald-500/15 text-emerald-500"
                          : log.action === "DELETE"
                          ? "bg-red-500/15 text-red-500"
                          : "bg-amber-500/15 text-amber-500"
                      }`}
                    >
                      {log.action}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 font-mono text-xs">{log.entity_table}</td>
                  <td className="px-4 py-2.5 max-w-xs truncate font-mono text-[11px] text-slate-500">
                    {JSON.stringify(log.new_data || log.old_data || {})}
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    <button onClick={() => setSelected(log)} className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-200 dark:hover:bg-slate-700">
                      <Info className="h-4 w-4" />
                    </button>
                  </td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                    No audit events logged yet.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {selected && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="card max-h-[90vh] w-full max-w-3xl overflow-y-auto p-6">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-lg font-bold">
                {selected.action} · {selected.entity_table}
              </h2>
              <button onClick={() => setSelected(null)} className="rounded p-1 hover:bg-slate-200 dark:hover:bg-slate-800">
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="grid gap-4 md:grid-cols-2 text-xs">
              <div>
                <p className="mb-1 font-bold text-slate-500">OLD DATA</p>
                <pre className="max-h-96 overflow-auto rounded-lg bg-slate-950 p-3 text-slate-200">
                  {selected.old_data ? JSON.stringify(selected.old_data, null, 2) : "null"}
                </pre>
              </div>
              <div>
                <p className="mb-1 font-bold text-slate-500">NEW DATA</p>
                <pre className="max-h-96 overflow-auto rounded-lg bg-slate-950 p-3 text-emerald-300">
                  {selected.new_data ? JSON.stringify(selected.new_data, null, 2) : "null"}
                </pre>
              </div>
            </div>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
