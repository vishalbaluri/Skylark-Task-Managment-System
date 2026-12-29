import { useEffect, useState } from "react";
import {
  AlertTriangle,
  ArrowDownToLine,
  ArrowUpFromLine,
  CheckCircle2,
  Package,
  Tv,
  ClipboardList,
} from "lucide-react";
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  CartesianGrid,
  Legend,
} from "recharts";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { Item, StockTransaction, TaskRow, TvDevice } from "../lib/types";
import { Link } from "react-router-dom";

export function DashboardPage() {
  const [items, setItems] = useState<Item[]>([]);
  const [txs, setTxs] = useState<StockTransaction[]>([]);
  const [tasks, setTasks] = useState<TaskRow[]>([]);
  const [tvs, setTvs] = useState<TvDevice[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const load = async () => {
      setLoading(true);
      const [iRes, txRes, tRes, tvRes] = await Promise.all([
        supabase.from("items").select("*, item_categories(name), item_units(code)").eq("is_active", true).limit(1000),
        supabase.from("stock_transactions").select("*").order("tx_date", { ascending: false }).limit(200),
        supabase.from("tasks").select("*").eq("is_archived", false).limit(1000),
        supabase.from("tv_devices").select("*").eq("is_active", true),
      ]);
      setItems((iRes.data as Item[]) || []);
      setTxs((txRes.data as StockTransaction[]) || []);
      setTasks((tRes.data as TaskRow[]) || []);
      setTvs((tvRes.data as TvDevice[]) || []);
      setLoading(false);
    };
    load();
  }, []);

  const lowStockItems = items.filter((i) => Number(i.current_stock) <= Number(i.min_stock_alert));
  const totalValue = items.reduce(
    (sum, i) => sum + Number(i.current_stock) * Number(i.unit_cost || 0),
    0,
  );
  const inwardCount = txs.filter((t) => t.tx_type === "INWARD").length;
  const outwardCount = txs.filter((t) => t.tx_type === "OUTWARD").length;

  const doneTasks = tasks.filter((t) => t.status === "DONE").length;
  const pendingTasks = tasks.filter((t) => t.status !== "DONE").length;
  const onlineTvs = tvs.filter(
    (tv) => Date.now() - new Date(tv.last_seen_at).getTime() < 5 * 60 * 1000,
  ).length;

  // Build 7-day movement chart
  const chartMap: Record<string, { date: string; Inward: number; Outward: number }> = {};
  for (let d = 6; d >= 0; d--) {
    const dt = new Date(Date.now() - d * 86400000).toISOString().slice(0, 10);
    chartMap[dt] = { date: dt.slice(5), Inward: 0, Outward: 0 };
  }
  for (const tx of txs) {
    if (chartMap[tx.tx_date]) {
      if (tx.tx_type === "INWARD") chartMap[tx.tx_date].Inward += 1;
      if (tx.tx_type === "OUTWARD") chartMap[tx.tx_date].Outward += 1;
    }
  }
  const chartData = Object.values(chartMap);

  return (
    <AppLayout title="Admin Dashboard">
      {loading ? (
        <div className="py-20 text-center text-sm text-slate-500">Loading live metrics…</div>
      ) : (
        <div className="space-y-6">
          {/* KPI Cards */}
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <KpiCard
              label="Total Active Items"
              value={String(items.length)}
              sub={`Est. Stock Value: ₹${totalValue.toLocaleString("en-IN", { maximumFractionDigits: 0 })}`}
              icon={Package}
              color="text-cyan-600 bg-cyan-500/10"
            />
            <KpiCard
              label="Low Stock Alerts"
              value={String(lowStockItems.length)}
              sub={lowStockItems.length > 0 ? "Needs restock / indent" : "All items healthy"}
              icon={AlertTriangle}
              color={
                lowStockItems.length > 0
                  ? "text-red-600 bg-red-500/10"
                  : "text-emerald-600 bg-emerald-500/10"
              }
            />
            <KpiCard
              label="Inward / Outward"
              value={`${inwardCount} / ${outwardCount}`}
              sub="Recent recorded transactions"
              icon={ArrowDownToLine}
              color="text-indigo-600 bg-indigo-500/10"
            />
            <KpiCard
              label="Tasks & TV Displays"
              value={`${doneTasks} Done · ${pendingTasks} Open`}
              sub={`${onlineTvs} / ${tvs.length} TV wallboard(s) online`}
              icon={Tv}
              color="text-amber-600 bg-amber-500/10"
            />
          </div>

          {/* Chart + Quick Actions */}
          <div className="grid gap-6 lg:grid-cols-3">
            <div className="card p-5 lg:col-span-2">
              <div className="mb-4 flex items-center justify-between">
                <h2 className="text-sm font-bold text-slate-900 dark:text-white">
                  7-Day Inward vs Outward Activity
                </h2>
                <Link to="/ledger" className="text-xs font-medium text-brand-700 hover:underline dark:text-cyan-400">
                  Open Stock Ledger →
                </Link>
              </div>
              <div className="h-64">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={chartData}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#33415533" />
                    <XAxis dataKey="date" tick={{ fontSize: 12 }} />
                    <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                    <Tooltip />
                    <Legend />
                    <Bar dataKey="Inward" fill="#10b981" radius={[4, 4, 0, 0]} />
                    <Bar dataKey="Outward" fill="#f59e0b" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="card p-5 space-y-3">
              <h2 className="text-sm font-bold text-slate-900 dark:text-white">Quick Actions</h2>
              <Link to="/inward" className="flex items-center gap-3 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-sm font-semibold text-emerald-700 hover:bg-emerald-500/20 dark:text-emerald-300">
                <ArrowDownToLine className="h-5 w-5" /> Record Inward (Receive)
              </Link>
              <Link to="/outward" className="flex items-center gap-3 rounded-lg border border-amber-500/30 bg-amber-500/10 p-3 text-sm font-semibold text-amber-700 hover:bg-amber-500/20 dark:text-amber-300">
                <ArrowUpFromLine className="h-5 w-5" /> Record Outward / Issue DC
              </Link>
              <Link to="/items" className="flex items-center gap-3 rounded-lg border border-cyan-500/30 bg-cyan-500/10 p-3 text-sm font-semibold text-cyan-700 hover:bg-cyan-500/20 dark:text-cyan-300">
                <Package className="h-5 w-5" /> Add / Manage Items
              </Link>
              <Link to="/tasks" className="flex items-center gap-3 rounded-lg border border-slate-300 p-3 text-sm font-semibold text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800">
                <ClipboardList className="h-5 w-5" /> Manage Employee Tasks
              </Link>
            </div>
          </div>

          {/* Low Stock Table */}
          <div className="card overflow-hidden">
            <div className="flex items-center justify-between border-b border-slate-200 px-5 py-3.5 dark:border-slate-800">
              <h2 className="flex items-center gap-2 text-sm font-bold text-slate-900 dark:text-white">
                <AlertTriangle className="h-4 w-4 text-red-500" />
                Low Stock Alert Items ({lowStockItems.length})
              </h2>
              <Link to="/items" className="text-xs font-medium text-brand-700 hover:underline dark:text-cyan-400">
                View All Items →
              </Link>
            </div>
            {lowStockItems.length === 0 ? (
              <div className="flex items-center gap-2 px-5 py-8 text-sm text-emerald-600 dark:text-emerald-400">
                <CheckCircle2 className="h-5 w-5" /> All active items are above their minimum alert threshold.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
                    <tr>
                      <th className="px-4 py-3">Part Number</th>
                      <th className="px-4 py-3">Item Name</th>
                      <th className="px-4 py-3">Category</th>
                      <th className="px-4 py-3">Bin</th>
                      <th className="px-4 py-3 text-right">Current</th>
                      <th className="px-4 py-3 text-right">Min Alert</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                    {lowStockItems.slice(0, 12).map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                        <td className="px-4 py-2.5 font-mono text-xs font-semibold">{item.part_number}</td>
                        <td className="px-4 py-2.5">{item.name}</td>
                        <td className="px-4 py-2.5 text-slate-500">{item.item_categories?.name || "—"}</td>
                        <td className="px-4 py-2.5 text-slate-500">{item.store_location || "—"}</td>
                        <td className="px-4 py-2.5 text-right font-bold text-red-600 dark:text-red-400">
                          {item.current_stock} {item.item_units?.code || ""}
                        </td>
                        <td className="px-4 py-2.5 text-right text-slate-500">{item.min_stock_alert}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}
    </AppLayout>
  );
}

function KpiCard({
  label,
  value,
  sub,
  icon: Icon,
  color,
}: {
  label: string;
  value: string;
  sub: string;
  icon: typeof Package;
  color: string;
}) {
  return (
    <div className="card p-5">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-xs font-medium text-slate-500 dark:text-slate-400">{label}</p>
          <p className="mt-1.5 text-2xl font-bold text-slate-900 dark:text-white">{value}</p>
          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">{sub}</p>
        </div>
        <div className={`rounded-xl p-2.5 ${color}`}>
          <Icon className="h-5 w-5" />
        </div>
      </div>
    </div>
  );
}
