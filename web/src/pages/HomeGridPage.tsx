import { useNavigate } from "react-router-dom";
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  BarChart3,
  BookOpen,
  Building2,
  ClipboardList,
  FileText,
  History,
  Package,
  ShieldCheck,
  Layers,
  ShoppingCart,
  Truck,
  Factory,
} from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { useAuth } from "../contexts/AuthContext";
import { ModuleKey } from "../lib/types";

interface Tile {
  to: string;
  title: string;
  subtitle: string;
  icon: typeof Package;
  color: string;
  module?: ModuleKey;
}

const TILES: Tile[] = [
  {
    to: "/dashboard",
    title: "Admin Dashboard",
    subtitle: "Inward/Outward KPIs, Low Stock & TV Status",
    icon: BarChart3,
    color: "bg-cyan-600",
  },
  {
    to: "/inward",
    title: "Inward (Receive)",
    subtitle: "PO / GRN receipts & invoice uploads",
    icon: ArrowDownToLine,
    color: "bg-emerald-600",
    module: "stores",
  },
  {
    to: "/outward",
    title: "Outward (Issue / DC)",
    subtitle: "Dispatch items, wastage & auto DC creation",
    icon: ArrowUpFromLine,
    color: "bg-amber-600",
    module: "stores",
  },
  {
    to: "/ledger",
    title: "Stock Ledger",
    subtitle: "Immutable Credit/Debit movements & balances",
    icon: BookOpen,
    color: "bg-indigo-600",
    module: "stores",
  },
  {
    to: "/challans",
    title: "Delivery Challans",
    subtitle: "Print Skylark DC PDF & upload signed POD",
    icon: FileText,
    color: "bg-violet-600",
    module: "sales",
  },
  {
    to: "/items",
    title: "Item Master & R&D",
    subtitle: "Components, finished goods, categories & bins",
    icon: Package,
    color: "bg-teal-600",
    module: "rnd_bom",
  },
  {
    to: "/bom",
    title: "Multi-Level BOM & Designs",
    subtitle: "Assembly trees, legends, alternates & Gerber files",
    icon: Layers,
    color: "bg-emerald-700",
    module: "rnd_bom",
  },
  {
    to: "/purchase",
    title: "Purchase (Indents → PO)",
    subtitle: "Approve indents, place POs & partial receive",
    icon: ShoppingCart,
    color: "bg-orange-600",
    module: "purchase",
  },
  {
    to: "/sales-orders",
    title: "Sales / Supply Orders",
    subtitle: "Customer orders & partial Delivery Challans",
    icon: Truck,
    color: "bg-purple-600",
    module: "sales",
  },
  {
    to: "/production",
    title: "Production & Job Cards",
    subtitle: "Availability check, + Indent & finished goods",
    icon: Factory,
    color: "bg-lime-700",
    module: "production",
  },
  {
    to: "/parties",
    title: "Customers & Suppliers",
    subtitle: "GST details, addresses & contacts",
    icon: Building2,
    color: "bg-sky-600",
    module: "stores",
  },
  {
    to: "/tasks",
    title: "Tasks & TV Wallboard",
    subtitle: "Live sync with Android mobile & TV apps",
    icon: ClipboardList,
    color: "bg-rose-600",
    module: "tasks",
  },
  {
    to: "/reports",
    title: "Reports & Exports",
    subtitle: "Excel (.xlsx) & formula-safe CSV downloads",
    icon: BarChart3,
    color: "bg-blue-600",
    module: "analytics",
  },
  {
    to: "/audit",
    title: "Audit Logs",
    subtitle: "Full change trail with Old/New JSON diffs",
    icon: History,
    color: "bg-slate-600",
    module: "audit_logs",
  },
  {
    to: "/users",
    title: "Users & Access",
    subtitle: "Per-department Access / No-Access control",
    icon: ShieldCheck,
    color: "bg-fuchsia-600",
    module: "users",
  },
];

export function HomeGridPage() {
  const navigate = useNavigate();
  const { profile, can } = useAuth();

  const visible = TILES.filter(
    (t) =>
      !t.module ||
      can(t.module, "view") ||
      (t.to === "/challans" && can("stores", "view")) ||
      (t.to === "/items" && can("stores", "view")),
  );

  return (
    <AppLayout title={`Hey ${profile?.display_name?.split(" ")[0] || "Team"} — Operations Hub`}>
      <div className="mb-6">
        <p className="text-sm text-slate-500 dark:text-slate-400">
          Select a department module below. All inventory movements, tasks, and logs sync live with Supabase and your Android apps.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {visible.map((tile) => {
          const Icon = tile.icon;
          return (
            <button
              key={tile.to}
              onClick={() => navigate(tile.to)}
              className="card group flex flex-col items-start p-5 text-left transition hover:-translate-y-0.5 hover:border-brand-500 hover:shadow-md"
            >
              <div
                className={`mb-4 flex h-12 w-12 items-center justify-center rounded-xl text-white shadow-sm ${tile.color} transition group-hover:scale-105`}
              >
                <Icon className="h-6 w-6" />
              </div>
              <h2 className="text-base font-bold text-slate-900 dark:text-white">{tile.title}</h2>
              <p className="mt-1 text-xs leading-relaxed text-slate-500 dark:text-slate-400">
                {tile.subtitle}
              </p>
            </button>
          );
        })}
      </div>
    </AppLayout>
  );
}
