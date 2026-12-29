import { useEffect, useState } from "react";
import { Tv, RefreshCw } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { TaskRow, TvDevice } from "../lib/types";

export function TasksAdminPage() {
  const [tasks, setTasks] = useState<TaskRow[]>([]);
  const [tvs, setTvs] = useState<TvDevice[]>([]);
  const [filter, setFilter] = useState<"ALL" | "TODO" | "IN_PROGRESS" | "DONE">("ALL");

  const load = async () => {
    const [tRes, tvRes] = await Promise.all([
      supabase.from("tv_display_tasks").select("*").order("updated_at", { ascending: false }).limit(500),
      supabase.from("tv_devices").select("*").order("name"),
    ]);
    setTasks((tRes.data as TaskRow[]) || []);
    setTvs((tvRes.data as TvDevice[]) || []);
  };

  useEffect(() => {
    load();
  }, []);

  const updateStatus = async (taskId: string, status: TaskRow["status"]) => {
    await supabase
      .from("tasks")
      .update({ status, completed_at: status === "DONE" ? new Date().toISOString() : null })
      .eq("id", taskId);
    await load();
  };

  const filtered = tasks.filter((t) => filter === "ALL" || t.status === filter);

  return (
    <AppLayout title="Tasks & TV Wallboard (Live Sync)">
      <div className="mb-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {tvs.map((tv) => {
          const online = tv.is_active && Date.now() - new Date(tv.last_seen_at).getTime() < 5 * 60 * 1000;
          return (
            <div key={tv.id} className="card flex items-center gap-3 p-4">
              <div className={`rounded-lg p-2 ${online ? "bg-emerald-500/15 text-emerald-500" : "bg-slate-500/15 text-slate-400"}`}>
                <Tv className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-bold">{tv.name}</p>
                <p className="text-xs text-slate-500">{tv.location || tv.layout_mode}</p>
              </div>
              <span className={`text-[10px] font-bold uppercase ${online ? "text-emerald-500" : "text-slate-400"}`}>
                {online ? "Online" : "Offline"}
              </span>
            </div>
          );
        })}
      </div>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
        <div className="flex gap-2">
          {(["ALL", "TODO", "IN_PROGRESS", "DONE"] as const).map((s) => (
            <button
              key={s}
              onClick={() => setFilter(s)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold ${filter === s ? "bg-brand-700 text-white" : "btn-secondary"}`}
            >
              {s.replace("_", " ")}
            </button>
          ))}
        </div>
        <button onClick={load} className="btn-secondary">
          <RefreshCw className="h-4 w-4" /> Refresh
        </button>
      </div>

      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Task</th>
                <th className="px-4 py-3">Employee</th>
                <th className="px-4 py-3">Category</th>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3">Priority</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {filtered.map((t) => (
                <tr key={t.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5">
                    <p className="font-semibold">{t.title}</p>
                    <p className="text-xs text-slate-500">{t.description}</p>
                  </td>
                  <td className="px-4 py-2.5 text-xs">{t.assignee_name || "—"}</td>
                  <td className="px-4 py-2.5 text-xs text-slate-500">{t.category_name || "—"}</td>
                  <td className="px-4 py-2.5 font-mono text-xs">{t.date_key}</td>
                  <td className="px-4 py-2.5 text-xs font-semibold">{t.priority}</td>
                  <td className="px-4 py-2.5">
                    <select
                      className="rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs dark:border-slate-700 dark:bg-slate-900"
                      value={t.status}
                      onChange={(e) => updateStatus(t.id, e.target.value as TaskRow["status"])}
                    >
                      <option value="TODO">To Do</option>
                      <option value="IN_PROGRESS">In Progress</option>
                      <option value="DONE">Done</option>
                    </select>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </AppLayout>
  );
}
