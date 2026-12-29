import { ReactNode } from "react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider, useAuth } from "./contexts/AuthContext";
import { LoginPage } from "./pages/LoginPage";
import { HomeGridPage } from "./pages/HomeGridPage";
import { DashboardPage } from "./pages/DashboardPage";
import { ItemsPage } from "./pages/ItemsPage";
import { PartiesPage } from "./pages/PartiesPage";
import { StockMovementPage } from "./pages/StockMovementPage";
import { StockLedgerPage } from "./pages/StockLedgerPage";
import { DeliveryChallansPage } from "./pages/DeliveryChallansPage";
import { TasksAdminPage } from "./pages/TasksAdminPage";
import { ReportsPage } from "./pages/ReportsPage";
import { AuditLogsPage } from "./pages/AuditLogsPage";
import { UsersAccessPage } from "./pages/UsersAccessPage";
import { BomBuilderPage } from "./pages/BomBuilderPage";
import { PurchasePage } from "./pages/PurchasePage";
import { SalesOrdersPage } from "./pages/SalesOrdersPage";
import { ProductionPage } from "./pages/ProductionPage";

function Protected({ children }: { children: ReactNode }) {
  const { profile, loading } = useAuth();
  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-950 text-sm text-slate-400">
        Loading Skylark Operations…
      </div>
    );
  }
  if (!profile) return <Navigate to="/login" replace />;
  return <>{children}</>;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<Protected><HomeGridPage /></Protected>} />
          <Route path="/dashboard" element={<Protected><DashboardPage /></Protected>} />
          <Route path="/items" element={<Protected><ItemsPage /></Protected>} />
          <Route path="/bom" element={<Protected><BomBuilderPage /></Protected>} />
          <Route path="/purchase" element={<Protected><PurchasePage /></Protected>} />
          <Route path="/sales-orders" element={<Protected><SalesOrdersPage /></Protected>} />
          <Route path="/production" element={<Protected><ProductionPage /></Protected>} />
          <Route path="/parties" element={<Protected><PartiesPage /></Protected>} />
          <Route path="/inward" element={<Protected><StockMovementPage mode="INWARD" /></Protected>} />
          <Route path="/outward" element={<Protected><StockMovementPage mode="OUTWARD" /></Protected>} />
          <Route path="/ledger" element={<Protected><StockLedgerPage /></Protected>} />
          <Route path="/challans" element={<Protected><DeliveryChallansPage /></Protected>} />
          <Route path="/tasks" element={<Protected><TasksAdminPage /></Protected>} />
          <Route path="/reports" element={<Protected><ReportsPage /></Protected>} />
          <Route path="/audit" element={<Protected><AuditLogsPage /></Protected>} />
          <Route path="/users" element={<Protected><UsersAccessPage /></Protected>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
