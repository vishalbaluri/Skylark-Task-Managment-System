import { FormEvent, useEffect, useState } from "react";
import { Plus, Pencil, Search } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { Party } from "../lib/types";

const EMPTY = {
  party_type: "supplier" as Party["party_type"],
  company_name: "",
  contact_name: "",
  phone: "",
  email: "",
  gst_number: "",
  billing_address: "",
  shipping_address: "",
};

export function PartiesPage() {
  const [parties, setParties] = useState<Party[]>([]);
  const [filterType, setFilterType] = useState<"all" | "supplier" | "customer">("all");
  const [search, setSearch] = useState("");
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Party | null>(null);
  const [form, setForm] = useState(EMPTY);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    const { data } = await supabase.from("parties").select("*").order("company_name");
    setParties((data as Party[]) || []);
  };

  useEffect(() => {
    load();
  }, []);

  const filtered = parties.filter((p) => {
    const tMatch = filterType === "all" || p.party_type === filterType || p.party_type === "both";
    const q = search.trim().toLowerCase();
    const qMatch =
      !q ||
      p.company_name.toLowerCase().includes(q) ||
      p.gst_number.toLowerCase().includes(q) ||
      p.phone.toLowerCase().includes(q);
    return tMatch && qMatch;
  });

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    const payload = {
      ...form,
      company_name: form.company_name.trim(),
      gst_number: form.gst_number.trim().toUpperCase(),
    };
    const res = editing
      ? await supabase.from("parties").update(payload).eq("id", editing.id)
      : await supabase.from("parties").insert(payload);
    if (res.error) setError(res.error.message);
    else {
      setModalOpen(false);
      await load();
    }
  };

  return (
    <AppLayout title="Customers & Suppliers">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative min-w-[220px]">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input className="input-base pl-9" placeholder="Search company, GST, phone…" value={search} onChange={(e) => setSearch(e.target.value)} />
          </div>
          {(["all", "supplier", "customer"] as const).map((t) => (
            <button
              key={t}
              onClick={() => setFilterType(t)}
              className={`rounded-lg px-3 py-2 text-xs font-semibold capitalize ${
                filterType === t ? "bg-brand-700 text-white" : "btn-secondary"
              }`}
            >
              {t}
            </button>
          ))}
        </div>
        <button
          onClick={() => {
            setEditing(null);
            setForm(EMPTY);
            setError(null);
            setModalOpen(true);
          }}
          className="btn-primary"
        >
          <Plus className="h-4 w-4" /> Add Party
        </button>
      </div>

      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Company</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Contact</th>
                <th className="px-4 py-3">GST No</th>
                <th className="px-4 py-3">Shipping Address</th>
                <th className="px-4 py-3 text-right">Edit</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {filtered.map((p) => (
                <tr key={p.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 font-semibold">{p.company_name}</td>
                  <td className="px-4 py-2.5">
                    <span className="rounded-full bg-cyan-500/10 px-2.5 py-0.5 text-xs font-medium capitalize text-cyan-700 dark:text-cyan-300">
                      {p.party_type}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-xs">
                    <p>{p.contact_name || "—"}</p>
                    <p className="text-slate-500">{p.phone || p.email}</p>
                  </td>
                  <td className="px-4 py-2.5 font-mono text-xs">{p.gst_number || "—"}</td>
                  <td className="px-4 py-2.5 text-xs text-slate-500 max-w-xs truncate">{p.shipping_address || p.billing_address || "—"}</td>
                  <td className="px-4 py-2.5 text-right">
                    <button
                      onClick={() => {
                        setEditing(p);
                        setForm({
                          party_type: p.party_type,
                          company_name: p.company_name,
                          contact_name: p.contact_name,
                          phone: p.phone,
                          email: p.email,
                          gst_number: p.gst_number,
                          billing_address: p.billing_address,
                          shipping_address: p.shipping_address,
                        });
                        setModalOpen(true);
                      }}
                      className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-200 dark:hover:bg-slate-700"
                    >
                      <Pencil className="h-4 w-4" />
                    </button>
                  </td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                    No customers or suppliers added yet.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <form onSubmit={handleSave} className="card w-full max-w-xl p-6 space-y-4">
            <h2 className="text-lg font-bold">{editing ? "Edit Party" : "Add Customer / Supplier"}</h2>
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-medium">Type</label>
                <select className="input-base" value={form.party_type} onChange={(e) => setForm({ ...form, party_type: e.target.value as Party["party_type"] })}>
                  <option value="supplier">Supplier (Inward)</option>
                  <option value="customer">Customer (Outward)</option>
                  <option value="both">Both</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Company Name *</label>
                <input required className="input-base" value={form.company_name} onChange={(e) => setForm({ ...form, company_name: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Contact Person</label>
                <input className="input-base" value={form.contact_name} onChange={(e) => setForm({ ...form, contact_name: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Phone</label>
                <input className="input-base" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Email</label>
                <input type="email" className="input-base" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">GST Number</label>
                <input className="input-base uppercase" value={form.gst_number} onChange={(e) => setForm({ ...form, gst_number: e.target.value })} />
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-medium">Shipping Address (used on DC)</label>
                <textarea rows={2} className="input-base" value={form.shipping_address} onChange={(e) => setForm({ ...form, shipping_address: e.target.value })} />
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block text-xs font-medium">Billing Address</label>
                <textarea rows={2} className="input-base" value={form.billing_address} onChange={(e) => setForm({ ...form, billing_address: e.target.value })} />
              </div>
            </div>
            {error && <div className="rounded-lg bg-red-500/10 px-3 py-2 text-xs text-red-400">{error}</div>}
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setModalOpen(false)} className="btn-secondary">Cancel</button>
              <button type="submit" className="btn-primary">Save</button>
            </div>
          </form>
        </div>
      )}
    </AppLayout>
  );
}
