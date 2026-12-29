import { FormEvent, useEffect, useState } from "react";
import { Plus, Trash2, Upload, FileText, Layers, ExternalLink } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { uploadFileToR2 } from "../lib/r2Upload";
import { Bom, BomItem, FileType, Item, ItemDocument } from "../lib/types";

export function BomBuilderPage() {
  const [boms, setBoms] = useState<Bom[]>([]);
  const [items, setItems] = useState<Item[]>([]);
  const [fileTypes, setFileTypes] = useState<FileType[]>([]);
  const [selectedBom, setSelectedBom] = useState<Bom | null>(null);
  const [bomItems, setBomItems] = useState<BomItem[]>([]);
  const [docs, setDocs] = useState<ItemDocument[]>([]);

  // Create BOM state
  const [newAssemblyId, setNewAssemblyId] = useState("");
  const [newStage, setNewStage] = useState("1");
  const [newVersion, setNewVersion] = useState("v1.0");

  // Add component line state
  const [compId, setCompId] = useState("");
  const [compQty, setCompQty] = useState("1");
  const [compLegend, setCompLegend] = useState("");
  const [compAlt, setCompAlt] = useState("");

  // Design file upload state
  const [docTypeId, setDocTypeId] = useState("");
  const [docVersion, setDocVersion] = useState("v1.0");
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadMaster = async () => {
    const [bRes, iRes, fRes] = await Promise.all([
      supabase
        .from("boms")
        .select("*, items(id, part_number, name, image_url, current_stock, item_units(code))")
        .order("updated_at", { ascending: false }),
      supabase.from("items").select("*, item_units(code), item_packages(name)").eq("is_active", true).order("part_number"),
      supabase.from("file_types").select("*").order("name"),
    ]);
    const list = (bRes.data as Bom[]) || [];
    setBoms(list);
    setItems((iRes.data as Item[]) || []);
    setFileTypes((fRes.data as FileType[]) || []);
    if (selectedBom) {
      const updated = list.find((x) => x.id === selectedBom.id) || null;
      setSelectedBom(updated);
    }
  };

  const loadBomDetails = async (bom: Bom) => {
    setSelectedBom(bom);
    const [biRes, dRes] = await Promise.all([
      supabase
        .from("bom_items")
        .select("*, items(id, part_number, name, manufacturer, current_stock, item_categories(name), item_packages(name), item_units(code))")
        .eq("bom_id", bom.id)
        .order("created_at"),
      supabase
        .from("item_documents")
        .select("*, file_types(name)")
        .eq("item_id", bom.assembly_item_id)
        .order("created_at", { ascending: false }),
    ]);
    setBomItems((biRes.data as BomItem[]) || []);
    setDocs((dRes.data as ItemDocument[]) || []);
  };

  useEffect(() => {
    loadMaster();
  }, []);

  const handleCreateBom = async (e: FormEvent) => {
    e.preventDefault();
    if (!newAssemblyId) return;
    setError(null);
    const { data, error: err } = await supabase
      .from("boms")
      .insert({
        assembly_item_id: newAssemblyId,
        stage_level: Number(newStage) || 1,
        version_label: newVersion.trim() || "v1.0",
      })
      .select("*, items(id, part_number, name, image_url, current_stock, item_units(code))")
      .single();
    if (err) {
      setError(err.message);
      return;
    }
    setNewAssemblyId("");
    await loadMaster();
    if (data) await loadBomDetails(data as Bom);
  };

  const handleAddComponent = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedBom || !compId) return;
    setError(null);
    const { error: err } = await supabase.from("bom_items").insert({
      bom_id: selectedBom.id,
      component_item_id: compId,
      qty_per_unit: Number(compQty) || 1,
      legend: compLegend.trim(),
      alternate_note: compAlt.trim(),
    });
    if (err) {
      setError(err.message);
      return;
    }
    setCompId("");
    setCompQty("1");
    setCompLegend("");
    setCompAlt("");
    await loadBomDetails(selectedBom);
  };

  const handleRemoveComponent = async (id: string) => {
    if (!selectedBom) return;
    await supabase.from("bom_items").delete().eq("id", id);
    await loadBomDetails(selectedBom);
  };

  const handleUploadDoc = async (file: File) => {
    if (!selectedBom) return;
    setUploading(true);
    setError(null);
    try {
      const url = await uploadFileToR2(file, "design_file");
      const { error: err } = await supabase.from("item_documents").insert({
        item_id: selectedBom.assembly_item_id,
        file_type_id: docTypeId || null,
        file_name: file.name,
        file_url: url,
        file_size_bytes: file.size,
        version_label: docVersion.trim() || "v1.0",
      });
      if (err) throw err;
      await loadBomDetails(selectedBom);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Upload failed");
    } finally {
      setUploading(false);
    }
  };

  const handleDeleteDoc = async (docId: string) => {
    if (!selectedBom) return;
    await supabase.from("item_documents").delete().eq("id", docId);
    await loadBomDetails(selectedBom);
  };

  const assemblyCandidates = items.filter((i) => !boms.some((b) => b.assembly_item_id === i.id));

  return (
    <AppLayout title="Multi-Level BOM & Design Repository">
      {error && (
        <div className="mb-4 rounded-lg border border-red-500/40 bg-red-500/10 px-4 py-2 text-xs text-red-400">
          {error}
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-12">
        {/* Left: BOM List & Create */}
        <div className="space-y-4 lg:col-span-4">
          <form onSubmit={handleCreateBom} className="card p-4 space-y-3">
            <h2 className="text-sm font-bold flex items-center gap-2">
              <Layers className="h-4 w-4 text-cyan-500" /> Create Assembly BOM
            </h2>
            <select required className="input-base" value={newAssemblyId} onChange={(e) => setNewAssemblyId(e.target.value)}>
              <option value="">— Select Assembly / Product —</option>
              {assemblyCandidates.map((it) => (
                <option key={it.id} value={it.id}>
                  {it.part_number} — {it.name}
                </option>
              ))}
            </select>
            <div className="grid grid-cols-2 gap-2">
              <select className="input-base" value={newStage} onChange={(e) => setNewStage(e.target.value)}>
                <option value="1">Level 1 (PCB)</option>
                <option value="2">Level 2 (Enclosure)</option>
                <option value="3">Level 3 (Final)</option>
              </select>
              <input className="input-base" value={newVersion} onChange={(e) => setNewVersion(e.target.value)} placeholder="Version" />
            </div>
            <button type="submit" className="btn-primary w-full">
              <Plus className="h-4 w-4" /> Create BOM
            </button>
          </form>

          <div className="card divide-y divide-slate-200 dark:divide-slate-800 max-h-[520px] overflow-y-auto">
            {boms.length === 0 ? (
              <p className="p-4 text-xs text-slate-500">No BOMs created yet.</p>
            ) : (
              boms.map((b) => (
                <button
                  key={b.id}
                  onClick={() => loadBomDetails(b)}
                  className={`flex w-full items-center gap-3 p-3.5 text-left transition hover:bg-slate-50 dark:hover:bg-slate-800/50 ${
                    selectedBom?.id === b.id ? "bg-brand-700/10 ring-1 ring-inset ring-brand-500" : ""
                  }`}
                >
                  {b.items?.image_url ? (
                    <img src={b.items.image_url} alt="" className="h-10 w-10 rounded-lg object-cover" />
                  ) : (
                    <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-slate-100 text-slate-400 dark:bg-slate-800">
                      <Layers className="h-5 w-5" />
                    </div>
                  )}
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-mono text-xs font-bold text-brand-700 dark:text-cyan-400">
                      {b.items?.part_number}
                    </p>
                    <p className="truncate text-xs text-slate-700 dark:text-slate-300">{b.items?.name}</p>
                    <p className="text-[10px] text-slate-500">
                      Level {b.stage_level} · {b.version_label} · Stock: {b.items?.current_stock ?? 0}
                    </p>
                  </div>
                </button>
              ))
            )}
          </div>
        </div>

        {/* Right: Selected BOM Components & Design Files */}
        <div className="space-y-6 lg:col-span-8">
          {!selectedBom ? (
            <div className="card flex h-64 items-center justify-center text-sm text-slate-500">
              Select a BOM on the left to manage components, legends, alternates & design files.
            </div>
          ) : (
            <>
              <div className="card p-5 space-y-4">
                <div className="flex items-start justify-between">
                  <div>
                    <p className="font-mono text-xs font-bold text-cyan-500">{selectedBom.items?.part_number}</p>
                    <h2 className="text-lg font-bold">{selectedBom.items?.name}</h2>
                    <p className="text-xs text-slate-500">
                      Stage Level {selectedBom.stage_level} · Version {selectedBom.version_label}
                    </p>
                  </div>
                </div>

                {/* Add Component Line */}
                <form onSubmit={handleAddComponent} className="grid gap-2 rounded-lg border border-slate-200 p-3 sm:grid-cols-12 dark:border-slate-800">
                  <div className="sm:col-span-5">
                    <select required className="input-base" value={compId} onChange={(e) => setCompId(e.target.value)}>
                      <option value="">— Add Component / Sub-BOM —</option>
                      {items
                        .filter((i) => i.id !== selectedBom.assembly_item_id)
                        .map((i) => (
                          <option key={i.id} value={i.id}>
                            {i.part_number} — {i.name}
                          </option>
                        ))}
                    </select>
                  </div>
                  <div className="sm:col-span-2">
                    <input type="number" step="0.0001" min="0.0001" required className="input-base" placeholder="Qty" value={compQty} onChange={(e) => setCompQty(e.target.value)} />
                  </div>
                  <div className="sm:col-span-2">
                    <input className="input-base" placeholder="Legend (C1,C2)" value={compLegend} onChange={(e) => setCompLegend(e.target.value)} />
                  </div>
                  <div className="sm:col-span-2">
                    <input className="input-base" placeholder="Alt part" value={compAlt} onChange={(e) => setCompAlt(e.target.value)} />
                  </div>
                  <div className="sm:col-span-1">
                    <button type="submit" className="btn-primary w-full !px-0">
                      <Plus className="h-4 w-4" />
                    </button>
                  </div>
                </form>

                {/* BOM Items Table */}
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-slate-50 uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
                      <tr>
                        <th className="px-3 py-2">Category</th>
                        <th className="px-3 py-2">Part Number</th>
                        <th className="px-3 py-2 text-right">Qty</th>
                        <th className="px-3 py-2">Legend</th>
                        <th className="px-3 py-2">Alternates</th>
                        <th className="px-3 py-2 text-right">Stock</th>
                        <th className="px-3 py-2"></th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
                      {bomItems.map((bi) => (
                        <tr key={bi.id}>
                          <td className="px-3 py-2 text-slate-500">{bi.items?.item_categories?.name || "—"}</td>
                          <td className="px-3 py-2">
                            <p className="font-mono font-semibold">{bi.items?.part_number}</p>
                            <p className="text-slate-500">{bi.items?.name} {bi.items?.item_packages?.name ? `· ${bi.items.item_packages.name}` : ""}</p>
                          </td>
                          <td className="px-3 py-2 text-right font-bold">{bi.qty_per_unit}</td>
                          <td className="px-3 py-2 text-slate-500">{bi.legend || "—"}</td>
                          <td className="px-3 py-2 text-slate-500">{bi.alternate_note || "—"}</td>
                          <td className="px-3 py-2 text-right font-semibold">{bi.items?.current_stock ?? 0}</td>
                          <td className="px-3 py-2 text-right">
                            <button onClick={() => handleRemoveComponent(bi.id)} className="text-red-500 hover:opacity-80">
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          </td>
                        </tr>
                      ))}
                      {bomItems.length === 0 && (
                        <tr>
                          <td colSpan={7} className="px-3 py-6 text-center text-slate-500">
                            No components added to this BOM yet.
                          </td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </div>
              </div>

              {/* Design / Gerber File Repository (R2) */}
              <div className="card p-5 space-y-4">
                <h3 className="text-sm font-bold flex items-center gap-2">
                  <FileText className="h-4 w-4 text-emerald-500" /> Design Repository (Gerber, Schematics, PCB — R2)
                </h3>
                <div className="flex flex-wrap items-center gap-2">
                  <select className="input-base !w-auto" value={docTypeId} onChange={(e) => setDocTypeId(e.target.value)}>
                    <option value="">File Type</option>
                    {fileTypes.map((ft) => <option key={ft.id} value={ft.id}>{ft.name}</option>)}
                  </select>
                  <input className="input-base !w-24" placeholder="v1.0" value={docVersion} onChange={(e) => setDocVersion(e.target.value)} />
                  <label className="btn-primary cursor-pointer">
                    <Upload className="h-4 w-4" /> {uploading ? "Uploading…" : "Upload File"}
                    <input
                      type="file"
                      className="hidden"
                      accept=".pdf,.zip,.jpg,.jpeg,.png,.webp,.gbr,.dsn,.pcb"
                      onChange={(e) => e.target.files?.[0] && handleUploadDoc(e.target.files[0])}
                    />
                  </label>
                </div>

                <div className="divide-y divide-slate-200 dark:divide-slate-800">
                  {docs.map((d) => (
                    <div key={d.id} className="flex items-center justify-between py-2.5 text-xs">
                      <div>
                        <p className="font-semibold">{d.file_name}</p>
                        <p className="text-slate-500">
                          {d.file_types?.name || "File"} · {d.version_label} · {new Date(d.created_at).toLocaleDateString("en-IN")}
                        </p>
                      </div>
                      <div className="flex items-center gap-2">
                        <a href={d.file_url} target="_blank" rel="noreferrer" className="btn-secondary !py-1 !px-2.5 !text-xs">
                          <ExternalLink className="h-3.5 w-3.5" /> Open
                        </a>
                        <button onClick={() => handleDeleteDoc(d.id)} className="rounded p-1 text-red-500 hover:bg-red-500/10">
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  ))}
                  {docs.length === 0 && <p className="py-3 text-xs text-slate-500">No design files uploaded yet.</p>}
                </div>
              </div>
            </>
          )}
        </div>
      </div>
    </AppLayout>
  );
}
