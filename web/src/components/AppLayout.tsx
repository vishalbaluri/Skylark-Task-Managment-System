import { ReactNode, useState } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import {
  LayoutGrid,
  BarChart3,
  Package,
  ArrowDownToLine,
  ArrowUpFromLine,
  BookOpen,
  FileText,
  Users,
  Building2,
  ClipboardList,
  ShieldCheck,
  History,
  LogOut,
  Moon,
  Sun,
  Menu,
  X,
  Layers,
  ShoppingCart,
  Truck,
  Factory,
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext";
import { COMPANY_BRANDING } from "../lib/branding";
import { ModuleKey } from "../lib/types";

interface NavItem {
  to: string;
  label: string;
  icon: typeof LayoutGrid;
  module?: ModuleKey;
}

const NAV_ITEMS: NavItem[] = [
  { to: "/", label: "Home Grid", icon: LayoutGrid },
  { to: "/dashboard", label: "Dashboard", icon: BarChart3 },
  { to: "/inward", label: "Inward (Receive)", icon: ArrowDownToLine, module: "stores" },
  { to: "/outward", label: "Outward (Issue / DC)", icon: ArrowUpFromLine, module: "stores" },
  { to: "/ledger", label: "Stock Ledger", icon: BookOpen, module: "stores" },
  { to: "/challans", label: "Delivery Challans", icon: FileText, module: "sales" },
  { to: "/items", label: "Item Master", icon: Package, module: "rnd_bom" },
  { to: "/bom", label: "BOM & Designs", icon: Layers, module: "rnd_bom" },
  { to: "/purchase", label: "Purchase (Indents/PO)", icon: ShoppingCart, module: "purchase" },
  { to: "/sales-orders", label: "Sales Orders", icon: Truck, module: "sales" },
  { to: "/production", label: "Production & Job Cards", icon: Factory, module: "production" },
  { to: "/parties", label: "Customers & Suppliers", icon: Building2, module: "stores" },
  { to: "/tasks", label: "Tasks & TV Wallboard", icon: ClipboardList, module: "tasks" },
  { to: "/reports", label: "Reports & Exports", icon: BarChart3, module: "analytics" },
  { to: "/audit", label: "Audit Logs", icon: History, module: "audit_logs" },
  { to: "/users", label: "Users & Access", icon: ShieldCheck, module: "users" },
];

export function AppLayout({ children, title }: { children: ReactNode; title: string }) {
  const { profile, can, darkMode, toggleDarkMode, signOut } = useAuth();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const navigate = useNavigate();

  const visibleItems = NAV_ITEMS.filter((item) => {
    if (!item.module) return true;
    return can(item.module, "view") || (item.to === "/challans" && can("stores", "view")) || (item.to === "/items" && can("stores", "view"));
  });

  const handleLogout = async () => {
    if (!window.confirm("Are you sure you want to log out?")) return;
    await signOut();
    navigate("/login");
  };

  return (
    <div className="min-h-screen flex bg-slate-50 dark:bg-slate-950">
      {/* Mobile overlay */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/50 lg:hidden no-print"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`no-print fixed inset-y-0 left-0 z-40 w-64 transform border-r border-slate-200 bg-white transition-transform dark:border-slate-800 dark:bg-slate-900 lg:static lg:translate-x-0 ${
          sidebarOpen ? "translate-x-0" : "-translate-x-full"
        } flex flex-col`}
      >
        <div className="flex h-16 items-center gap-3 border-b border-slate-200 px-4 dark:border-slate-800">
          <img
            src={COMPANY_BRANDING.logoUrl}
            alt="Skylark"
            className="h-9 w-9 rounded-lg object-cover ring-1 ring-slate-200 dark:ring-slate-700"
          />
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-bold tracking-tight text-slate-900 dark:text-white">
              {COMPANY_BRANDING.appTitle}
            </p>
            <p className="truncate text-[11px] text-slate-500 dark:text-slate-400">
              Embedded Systems
            </p>
          </div>
          <button
            onClick={() => setSidebarOpen(false)}
            className="rounded-lg p-1 text-slate-500 hover:bg-slate-100 lg:hidden dark:hover:bg-slate-800"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav className="flex-1 overflow-y-auto p-3 space-y-1">
          {visibleItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.to === "/"}
                onClick={() => setSidebarOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${
                    isActive
                      ? "bg-brand-700 text-white shadow-sm"
                      : "text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-300 dark:hover:bg-slate-800 dark:hover:text-white"
                  }`
                }
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span className="truncate">{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="border-t border-slate-200 p-3 dark:border-slate-800">
          <div className="flex items-center gap-3 rounded-lg bg-slate-50 p-2.5 dark:bg-slate-800/60">
            {profile?.avatar_url ? (
              <img
                src={profile.avatar_url}
                alt={profile.display_name}
                className="h-9 w-9 rounded-full object-cover"
              />
            ) : (
              <div
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-sm font-bold text-white"
                style={{ backgroundColor: profile?.avatar_color_hex || "#0E7490" }}
              >
                {(profile?.display_name || "U").slice(0, 1).toUpperCase()}
              </div>
            )}
            <div className="min-w-0 flex-1">
              <p className="truncate text-sm font-semibold text-slate-900 dark:text-white">
                {profile?.display_name}
              </p>
              <p className="truncate text-xs text-slate-500 dark:text-slate-400">
                {profile?.designation || profile?.role.toUpperCase()}
              </p>
            </div>
          </div>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="no-print sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-200 bg-white/90 px-4 backdrop-blur dark:border-slate-800 dark:bg-slate-900/90 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              onClick={() => setSidebarOpen(true)}
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden dark:text-slate-300 dark:hover:bg-slate-800"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-slate-900 dark:text-white">
                {title}
              </h1>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={toggleDarkMode}
              title="Toggle theme"
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              {darkMode ? <Sun className="h-5 w-5" /> : <Moon className="h-5 w-5" />}
            </button>
            <button
              onClick={handleLogout}
              title="Log out"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-100 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
            >
              <LogOut className="h-4 w-4" />
              <span className="hidden sm:inline">Logout</span>
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 max-w-[1440px] w-full mx-auto">{children}</main>
      </div>
    </div>
  );
}
