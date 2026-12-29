import { FormEvent, useEffect, useState } from "react";
import { Plus, Search, Pencil, Image as ImageIcon, Download, AlertTriangle } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { uploadFileToR2 } from "../lib/r2Upload";
import { exportToExcel } from "../lib/exports";
import { Item, ItemCategory, ItemPackage, ItemUnit } from "../lib/types";
import { useAuth } from "../contexts/AuthContext";

const EMPTY_FORM = {
  part_number: "",
  name: "",
  description: "",
  item_type: "component" as Item["item_type"],
  manufacturer: "",
  category_id: "",
  unit_id: "",
  package_id: "",
  store_location: "",
  hsn_code: "",
  min_stock_alert: "0",
  unit_cost: "0",
  image_url: "",
};

export function ItemsPage() {
  const { can } = useAuth();
  const [items, setItems] = useState<Item[]>([]);
  const [categories, setCategories] = useState<ItemCategory[]>([]);
  const [units, setUnits] = useState<ItemUnit[]>([]);
  const [packages, setPackages] = useState<ItemPackage[]>([]);
  const [search, setSearch] = useState("");
  const [showLowOnly, setShowLowOnly] = useState(false);
  const [editing, setEditing] = useState<Item | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadAll = async () => {
    const [iRes, cRes, uRes, pRes] = await Promise.all([
      supabase
        .from("items")
        .select("*, item_categories(name), item_units(code), item_packages(name)")
        .order("updated_at", { ascending: false })
        .limit(1000),
      supabase.from("item_categories").select("*").order("name"),
      supabase.from("item_units").select("*").order("code"),
      supabase.from("item_packages").select("*").order("name"),
    ]);
    setItems((iRes.data as Item[]) || []);
    setCategories((cRes.data as ItemCategory[]) || []);
    setUnits((uRes.data as ItemUnit[]) || []);
    setPackages((pRes.data as ItemPackage[]) || []);
  };

  useEffect(() => {
    loadAll();
  }, []);

  const filtered = items.filter((i) => {
    const q = search.trim().toLowerCase();
    const matchesQ =
      !q ||
      i.part_number.toLowerCase().includes(q) ||
      i.name.toLowerCase().includes(q) ||
      i.manufacturer.toLowerCase().includes(q) ||
      i.store_location.toLowerCase().includes(q);
    const matchesLow = !showLowOnly || Number(i.current_stock) <= Number(i.min_stock_alert);
    return matchesQ && matchesLow;
  });

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setError(null);
    setModalOpen(true);
  };

  const openEdit = (item: Item) => {
    setEditing(item);
    setForm({
      part_number: item.part_number,
      name: item.name,
      description: item.description,
      item_type: item.item_type,
      manufacturer: item.manufacturer,
      category_id: item.category_id || "",
      unit_id: item.unit_id || "",
      package_id: item.package_id || "",
      store_location: item.store_location,
      hsn_code: item.hsn_code,
      min_stock_alert: String(item.min_stock_alert),
      unit_cost: String(item.unit_cost),
      image_url: item.image_url || "",
    });
    setError(null);
    setModalOpen(true);
  };

  const handleImageUpload = async (file: File) => {
    setUploading(true);
    setError(null);
    try {
      const url = await uploadFileToR2(file, "item_image");
      setForm((f) => ({ ...f, image_url: url }));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Image upload failed");
    } finally {
      setUploading(false);
    }
  };

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload = {
        part_number: form.part_number.trim(),
        name: form.name.trim(),
        description: form.description.trim(),
        item_type: form.item_type,
        manufacturer: form.manufacturer.trim(),
        category_id: form.category_id || null,
        unit_id: form.unit_id || null,
        package_id: form.package_id || null,
        store_location: form.store_location.trim(),
        hsn_code: form.hsn_code.trim(),
        min_stock_alert: Number(form.min_stock_alert) || 0,
        unit_cost: Number(form.unit_cost) || 0,
        image_url: form.image_url || null,
      };
      const res = editing
        ? await supabase.from("items").update(payload).eq("id", editing.id)
        : await supabase.from("items").insert(payload);
      if (res.error) throw res.error;
      setModalOpen(false);
      await loadAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Save failed");
    } finally {
      setSaving(false);
    }
  };

  const handleExport = () => {
    exportToExcel(
      filtered.map((i) => ({
        "Part Number": i.part_number,
        Name: i.name,
        Type: i.item_type,
        Category: i.item_categories?.name || "",
        Package: i.item_packages?.name || "",
        Manufacturer: i.manufacturer,
        "Bin Location": i.store_location,
        "HSN Code": i.hsn_code,
        "Current Stock": i.current_stock,
        Unit: i.item_units?.code || "",
        "Min Alert": i.min_stock_alert,
        "Unit Cost (INR)": i.unit_cost,
      })),
      "Items",
      `skylark_items_${new Date().toISOString().slice(0, 10)}.xlsx`,
    );
  };

  return (
    <AppLayout title="Item Master & R&D Catalog">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-1 flex-wrap items-center gap-2">
          <div className="relative min-w-[220px] flex-1 max-w-sm">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search part no, name, bin…"
              className="input-base pl-9"
            />
          </div>
          <button
            onClick={() => setShowLowOnly((v) => !v)}
            className={`btn-secondary ${showLowOnly ? "!border-red-500 !text-red-500" : ""}`}
          >
            <AlertTriangle className="h-4 w-4" /> Low Stock Only
          </button>
        </div>

        <div className="flex items-center gap-2">
          <button onClick={handleExport} className="btn-secondary">
            <Download className="h-4 w-4" /> Export Excel
          </button>
          {(can("rnd_bom", "create") || can("stores", "create")) && (
            <button onClick={openCreate} className="btn-primary">
              <Plus className="h-4 w-4" /> Add Item
            </button>
          )}
        </div>
      </div>

      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Item</th>
                <th className="px-4 py-3">Part No</th>
                <th className="px-4 py-3">Category / Pkg</th>
                <th className="px-4 py-3">Bin</th>
                <th className="px-4 py-3 text-right">Stock</th>
                <th className="px-4 py-3 text-right">Cost (₹)</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                    No items found. Add your first electronic component or finished product.
                  </td>
                </tr>
              ) : (
                filtered.map((item) => {
                  const isLow = Number(item.current_stock) <= Number(item.min_stock_alert);
                  return (
                    <tr key={item.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                      <td className="px-4 py-2.5">
                        <div className="flex items-center gap-3">
                          {item.image_url ? (
                            <img src={item.image_url} alt={item.name} className="h-10 w-10 rounded-lg object-cover ring-1 ring-slate-200 dark:ring-slate-700" />
                          ) : (
                            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-slate-100 text-slate-400 dark:bg-slate-800">
                              <ImageIcon className="h-5 w-5" />
                            </div>
                          )}
                          <div>
                            <p className="font-semibold text-slate-900 dark:text-white">{item.name}</p>
                            <p className="text-xs text-slate-500">{item.manufacturer || item.item_type}</p>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-2.5 font-mono text-xs">{item.part_number}</td>
                      <td className="px-4 py-2.5 text-xs">
                        <p>{item.item_categories?.name || "—"}</p>
                        <p className="text-slate-500">{item.item_packages?.name || ""}</p>
                      </td>
                      <td className="px-4 py-2.5 text-xs text-slate-500">{item.store_location || "—"}</td>
                      <td className={`px-4 py-2.5 text-right font-bold ${isLow ? "text-red-500" : "text-emerald-600 dark:text-emerald-400"}`}>
                        {item.current_stock} {item.item_units?.code || ""}
                        {isLow && <span className="block text-[10px] font-normal">Min: {item.min_stock_alert}</span>}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-600 dark:text-slate-300">
                        {Number(item.unit_cost).toFixed(2)}
                      </td>
                      <td className="px-4 py-2.5 text-right">
                        <button
                          onClick={() => openEdit(item)}
                          className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-200 dark:hover:bg-slate-700"
                        >
                          <Pencil className="h-4 w-4" />
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <form onSubmit={handleSave} className="card max-h-[90vh] w-full max-w-2xl overflow-y-auto p-6 space-y-4">
            <h2 className="text-lg font-bold">{editing ? "Edit Item" : "New Stock Item"}</h2>
            {!editing && (
              <p className="text-xs text-slate-500">
                Opening stock is always recorded via <b>Inward (Receive)</b> so your Stock Ledger stays 100% accurate.
              </p>
            )}
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-medium">Part Number *</label>
                <input required className="input-base" value={form.part_number} onChange={(e) => setForm({ ...form, part_number: e.target.value })} placeholder="e.g. UCOM-03-PCB" />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Item Name *</label>
                <input required className="input-base" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="e.g. UCom-03 Bare PCB" />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Item Type</label>
                <select className="input-base" value={form.item_type} onChange={(e) => setForm({ ...form, item_type: e.target.value as Item["item_type"] })}>
                  <option value="component">Component</option>
                  <option value="sub_assembly">Sub-Assembly</option>
                  <option value="finished_product">Finished Product</option>
                  <option value="consumable">Consumable</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Manufacturer</label>
                <input className="input-base" value={form.manufacturer} onChange={(e) => setForm({ ...form, manufacturer: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Category</label>
                <select className="input-base" value={form.category_id} onChange={(e) => setForm({ ...form, category_id: e.target.value })}>
                  <option value="">— Select —</option>
                  {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">IC Package</label>
                <select className="input-base" value={form.package_id} onChange={(e) => setForm({ ...form, package_id: e.target.value })}>
                  <option value="">— Select —</option>
                  {packages.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Unit</label>
                <select className="input-base" value={form.unit_id} onChange={(e) => setForm({ ...form, unit_id: e.target.value })}>
                  <option value="">— Select —</option>
                  {units.map((u) => <option key={u.id} value={u.id}>{u.code} — {u.name}</option>)}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Store Bin Location</label>
                <input className="input-base" value={form.store_location} onChange={(e) => setForm({ ...form, store_location: e.target.value })} placeholder="e.g. Rack-A / Bin-12" />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Min Stock Alert</label>
                <input type="number" step="0.001" min="0" className="input-base" value={form.min_stock_alert} onChange={(e) => setForm({ ...form, min_stock_alert: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Unit Cost (₹)</label>
                <input type="number" step="0.01" min="0" className="input-base" value={form.unit_cost} onChange={(e) => setForm({ ...form, unit_cost: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">HSN Code</label>
                <input className="input-base" value={form.hsn_code} onChange={(e) => setForm({ ...form, hsn_code: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Item Image (R2)</label>
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  onChange={(e) => e.target.files?.[0] && handleImageUpload(e.target.files[0])}
                  className="block w-full text-xs text-slate-500 file:mr-2 file:rounded-lg file:border-0 file:bg-brand-700 file:px-3 file:py-1.5 file:text-xs file:text-white"
                />
                {uploading && <span className="text-xs text-cyan-500">Uploading to Cloudflare R2…</span>}
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-medium">Description</label>
                <textarea rows={2} className="input-base" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
              </div>
            </div>

            {error && <div className="rounded-lg bg-red-500/10 px-3 py-2 text-xs text-red-400">{error}</div>}

            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setModalOpen(false)} className="btn-secondary">Cancel</button>
              <button type="submit" disabled={saving || uploading} className="btn-primary">
                {saving ? "Saving…" : editing ? "Save Changes" : "Create Item"}
              </button>
            </div>
          </form>
        </div>
      )}
    </AppLayout>
  );
}
