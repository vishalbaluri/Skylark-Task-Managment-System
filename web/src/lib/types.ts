export type ModuleKey =
  | "stores"
  | "purchase"
  | "sales"
  | "production"
  | "rnd_bom"
  | "analytics"
  | "audit_logs"
  | "tasks"
  | "users";

export const ALL_MODULES: { key: ModuleKey; label: string; description: string }[] = [
  { key: "stores", label: "Stores & Ledger", description: "Inward, outward & stock ledger" },
  { key: "purchase", label: "Purchase", description: "Suppliers, indents & POs" },
  { key: "sales", label: "Sales & DC", description: "Customers, orders & delivery challans" },
  { key: "production", label: "Production", description: "Job cards & stock availability" },
  { key: "rnd_bom", label: "R&D / BOM & Items", description: "Item master, categories & design files" },
  { key: "tasks", label: "Tasks & TV", description: "Employee tasks & TV wallboard sync" },
  { key: "analytics", label: "Reports & Analytics", description: "Exports, summaries & low stock" },
  { key: "audit_logs", label: "Audit Logs", description: "Action history & before/after diffs" },
  { key: "users", label: "User Access", description: "Accounts & module permissions" },
];

export interface Profile {
  id: string;
  email: string;
  display_name: string;
  role: "admin" | "user" | "tv";
  department: string | null;
  designation: string | null;
  avatar_color_hex: string;
  avatar_url: string | null;
  is_active: boolean;
  created_at: string;
}

export interface ModulePermission {
  id?: string;
  profile_id: string;
  module_key: ModuleKey;
  can_view: boolean;
  can_create: boolean;
  can_edit: boolean;
  can_delete: boolean;
}

export interface ItemCategory {
  id: string;
  parent_id: string | null;
  name: string;
  code: string | null;
  description: string;
  is_active: boolean;
}

export interface ItemUnit {
  id: string;
  code: string;
  name: string;
}

export interface ItemPackage {
  id: string;
  name: string;
  description: string;
}

export interface Item {
  id: string;
  part_number: string;
  name: string;
  description: string;
  item_type: "component" | "sub_assembly" | "finished_product" | "consumable";
  manufacturer: string;
  category_id: string | null;
  unit_id: string | null;
  package_id: string | null;
  store_location: string;
  hsn_code: string;
  current_stock: number;
  min_stock_alert: number;
  unit_cost: number;
  image_url: string | null;
  is_active: boolean;
  updated_at: string;
  item_categories?: { name: string } | null;
  item_units?: { code: string } | null;
  item_packages?: { name: string } | null;
}

export interface Party {
  id: string;
  party_type: "customer" | "supplier" | "both";
  company_name: string;
  contact_name: string;
  phone: string;
  email: string;
  gst_number: string;
  billing_address: string;
  shipping_address: string;
  is_active: boolean;
  created_at: string;
}

export interface StockTransaction {
  id: string;
  tx_number: string;
  tx_type: "INWARD" | "OUTWARD" | "ADJUSTMENT" | "WASTAGE";
  source_type: string;
  source_ref: string;
  party_id: string | null;
  invoice_no: string;
  po_number: string;
  shipping_address: string;
  receiver_name: string;
  notes: string;
  document_url: string | null;
  tx_date: string;
  created_by: string | null;
  created_at: string;
  parties?: { company_name: string; gst_number?: string; phone?: string; shipping_address?: string } | null;
  profiles?: { display_name: string } | null;
}

export interface StockTxItem {
  id: string;
  tx_id: string;
  item_id: string;
  action: "CREDIT" | "DEBIT";
  qty: number;
  unit_cost: number;
  remarks: string;
  items?: { part_number: string; name: string; hsn_code?: string; item_units?: { code: string } | null } | null;
}

export interface StockLedgerRow {
  id: string;
  tx_id: string;
  item_id: string;
  action: "CREDIT" | "DEBIT";
  source_type: string;
  source_ref: string;
  tx_number: string;
  qty: number;
  balance_after: number;
  created_at: string;
  items?: { part_number: string; name: string; item_packages?: { name: string } | null; item_units?: { code: string } | null } | null;
  profiles?: { display_name: string } | null;
}

export interface DeliveryChallan {
  id: string;
  dc_number: string;
  tx_id: string;
  party_id: string | null;
  po_number: string;
  shipping_address: string;
  receiver_name: string;
  pod_url: string | null;
  status: "ISSUED" | "DELIVERED" | "CANCELLED";
  issued_date: string;
  created_at: string;
  parties?: { company_name: string; gst_number: string; phone: string; shipping_address: string; billing_address: string } | null;
  profiles?: { display_name: string } | null;
}

export interface AuditLogRow {
  id: string;
  actor_id: string | null;
  actor_name: string;
  action: "CREATE" | "UPDATE" | "DELETE";
  entity_table: string;
  entity_id: string;
  old_data: Record<string, unknown> | null;
  new_data: Record<string, unknown> | null;
  created_at: string;
}

export interface TaskRow {
  id: string;
  title: string;
  description: string;
  status: "TODO" | "IN_PROGRESS" | "DONE";
  priority: "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";
  assignee_id: string;
  assignee_name?: string;
  category_name?: string | null;
  date_key: string;
  due_at: string | null;
  completed_at: string | null;
  is_archived: boolean;
  updated_at: string;
}

export interface TvDevice {
  id: string;
  profile_id: string;
  name: string;
  location: string;
  layout_mode: string;
  is_active: boolean;
  last_seen_at: string;
  app_version: string;
}

// Phase 3 NIYAM ERP types
export interface FileType {
  id: string;
  name: string;
  extensions: string;
}

export interface ItemDocument {
  id: string;
  item_id: string;
  file_type_id: string | null;
  file_name: string;
  file_url: string;
  file_size_bytes: number | null;
  version_label: string;
  created_at: string;
  file_types?: { name: string } | null;
}

export interface Bom {
  id: string;
  assembly_item_id: string;
  version_label: string;
  stage_level: number;
  notes: string;
  is_active: boolean;
  updated_at: string;
  items?: {
    id: string;
    part_number: string;
    name: string;
    image_url: string | null;
    current_stock: number;
    item_units?: { code: string } | null;
  } | null;
}

export interface BomItem {
  id: string;
  bom_id: string;
  component_item_id: string;
  qty_per_unit: number;
  legend: string;
  alternate_note: string;
  items?: {
    id: string;
    part_number: string;
    name: string;
    manufacturer: string;
    current_stock: number;
    item_categories?: { name: string } | null;
    item_packages?: { name: string } | null;
    item_units?: { code: string } | null;
  } | null;
}

export interface PurchaseIndent {
  id: string;
  indent_number: string;
  item_id: string;
  qty: number;
  purpose: string;
  status: "PENDING" | "APPROVED" | "ORDERED" | "REJECTED";
  created_at: string;
  items?: { part_number: string; name: string; unit_cost: number; item_units?: { code: string } | null } | null;
  profiles?: { display_name: string } | null;
}

export interface PurchaseOrder {
  id: string;
  po_number: string;
  supplier_id: string;
  po_date: string;
  expected_date: string | null;
  status: "ORDERED" | "PARTIAL_RECEIVED" | "COMPLETED" | "CANCELLED";
  notes: string;
  parties?: { company_name: string } | null;
}

export interface PurchaseOrderItem {
  id: string;
  po_id: string;
  item_id: string;
  indent_id: string | null;
  ordered_qty: number;
  received_qty: number;
  unit_cost: number;
  items?: { part_number: string; name: string; item_units?: { code: string } | null } | null;
}

export interface SalesOrder {
  id: string;
  so_number: string;
  customer_po_no: string;
  customer_id: string;
  order_date: string;
  delivery_date: string | null;
  status: "ACCEPTED" | "PARTIAL_DELIVERED" | "COMPLETED" | "CANCELLED";
  shipping_address: string;
  notes: string;
  parties?: { company_name: string; shipping_address: string; billing_address: string } | null;
}

export interface SalesOrderItem {
  id: string;
  so_id: string;
  item_id: string;
  ordered_qty: number;
  delivered_qty: number;
  unit_price: number;
  items?: { part_number: string; name: string; current_stock: number; item_units?: { code: string } | null } | null;
}

export interface JobCard {
  id: string;
  jc_number: string;
  bom_id: string;
  assembly_item_id: string;
  target_qty: number;
  completed_qty: number;
  wastage_qty: number;
  execution_type: "IN_HOUSE" | "OUTSOURCED";
  vendor_id: string | null;
  target_date: string | null;
  status: "PLANNED" | "IN_PROGRESS" | "COMPLETED" | "TERMINATED";
  notes: string;
  created_at: string;
  items?: { part_number: string; name: string; item_units?: { code: string } | null } | null;
  parties?: { company_name: string } | null;
}
