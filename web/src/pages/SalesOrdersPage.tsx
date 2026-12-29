import { FormEvent, useEffect, useState } from "react";
import { Plus, Truck, X } from "lucide-react";
import { Link } from "react-router-dom";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { Item, Party, SalesOrder, SalesOrderItem } from "../lib/types";

export function SalesOrdersPage() {
  const [orders, setOrders] = useState<SalesOrder[]>([]);
  const [customers, setCustomers] = useState<Party[]>([]);
  const [items, setItems] = useState<Item[]>([]);
  const [showCreate, setShowCreate] = useState(false);

  const [customerId, setCustomerId] = useState("");
  const [customerPo, setCustomerPo] = useState("");
  const [deliveryDate, setDeliveryDate] = useState("");
  const [itemId, setItemId] = useState("");
  const [qty, setQty] = useState("1");

  const [deliverSo, setDeliverSo] = useState<SalesOrder | null>(null);
  const [soLines, setSoLines] = useState<SalesOrderItem[]>([]);
  const [shipQtyMap, setShipQtyMap] = useState<Record<string, string>>({});
  const [receiverName, setReceiverName] = useState("");

  const [msg, setMsg] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadAll = async () => {
    const [oRes, cRes, iRes] = await Promise.all([
      supabase.from("sales_orders").select("*, parties(company_name, shipping_address, billing_address)").order("created_at", { ascending: false }).limit(200),
      supabase.from("parties").select("*").in("party_type", ["customer", "both"]).order("company_name"),
      supabase.from("items").select("*, item_units(code)").eq("is_active", true).order("part_number"),
    ]);
    setOrders((oRes.data as SalesOrder[]) || []);
    setCustomers((cRes.data as Party[]) || []);
    setItems((iRes.data as Item[]) || []);
  };

  useEffect(() => {
    loadAll();
  }, []);

  const createSo = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setMsg(null);
    const { data: soNum, error: nErr } = await supabase.rpc("next_doc_number", { p_prefix: "SO" });
    if (nErr) return setError(nErr.message);

    const cust = customers.find((c) => c.id === customerId);
    const { data: so, error: sErr } = await supabase
      .from("sales_orders")
      .insert({
        so_number: soNum,
        customer_id: customerId,
        customer_po_no: customerPo.trim(),
        delivery_date: deliveryDate || null,
        shipping_address: cust?.shipping_address || cust?.billing_address || "",
        status: "ACCEPTED",
      })
      .select()
      .single();
    if (sErr || !so) return setError(sErr?.message || "Failed to create Sales Order");

    const it = items.find((i) => i.id === itemId);
    await supabase.from("sales_order_items").insert({
      so_id: so.id,
      item_id: itemId,
      ordered_qty: Number(qty) || 1,
      delivered_qty: 0,
      unit_price: it?.unit_cost || 0,
    });
    setShowCreate(false);
    setCustomerId("");
    setCustomerPo("");
    setItemId("");
    setQty("1");
    setMsg(`Created Sales Order ${soNum}.`);
    await loadAll();
  };

  const openDeliver = async (so: SalesOrder) => {
    setDeliverSo(so);
    setReceiverName("");
    const { data } = await supabase
      .from("sales_order_items")
      .select("*, items(part_number, name, current_stock, item_units(code))")
      .eq("so_id", so.id);
    const list = (data as SalesOrderItem[]) || [];
    setSoLines(list);
    const init: Record<string, string> = {};
    for (const l of list) {
      init[l.id] = String(Math.max(0, Number(l.ordered_qty) - Number(l.delivered_qty)));
    }
    setShipQtyMap(init);
  };

  const submitDeliver = async () => {
    if (!deliverSo) return;
    setError(null);
    const linesToShip = soLines
      .map((l) => ({ line: l, qty: Number(shipQtyMap[l.id] || 0) }))
      .filter((x) => x.qty > 0);
    if (linesToShip.length === 0) return setError("Enter dispatch quantity > 0.");

    const { data: txRes, error: rpcErr } = await supabase.rpc("record_stock_movement", {
      p_tx_type: "OUTWARD",
      p_source_type: "SALES_ORDER",
      p_source_ref: deliverSo.so_number,
      p_party_id: deliverSo.customer_id,
      p_invoice_no: "",
      p_po_number: deliverSo.customer_po_no || deliverSo.so_number,
      p_shipping_address: deliverSo.shipping_address,
      p_receiver_name: receiverName.trim(),
      p_notes: `Dispatch for ${deliverSo.so_number}`,
      p_document_url: null,
      p_tx_date: new Date().toISOString().slice(0, 10),
      p_lines: linesToShip.map((x) => ({
        item_id: x.line.item_id,
        qty: x.qty,
        unit_cost: x.line.unit_price,
        remarks: deliverSo.so_number,
      })),
      p_create_dc: true,
    });
    if (rpcErr) return setError(rpcErr.message);

    let allDone = true;
    for (const l of soLines) {
      const added = Number(shipQtyMap[l.id] || 0);
      const newDel = Number(l.delivered_qty) + Math.max(0, added);
      if (newDel < Number(l.ordered_qty)) allDone = false;
      if (added > 0) {
        await supabase.from("sales_order_items").update({ delivered_qty: newDel }).eq("id", l.id);
      }
    }
    await supabase
      .from("sales_orders")
      .update({ status: allDone ? "COMPLETED" : "PARTIAL_DELIVERED" })
      .eq("id", deliverSo.id);

    setDeliverSo(null);
    setMsg(`Issued Delivery Challan ${(txRes as any)?.dc_number} & debited stock.`);
    await loadAll();
  };

  return (
    <AppLayout title="Sales / Supply Orders">
      <div className="mb-4 flex items-center justify-between">
        <p className="text-sm text-slate-500">Track customer orders with partial deliveries and one-click Delivery Challan generation.</p>
        <button onClick={() => setShowCreate(true)} className="btn-primary">
          <Plus className="h-4 w-4" /> New Sales Order
        </button>
      </div>

      {error && <div className="mb-4 rounded-lg bg-red-500/10 px-4 py-2 text-xs text-red-400">{error}</div>}
      {msg && (
        <div className="mb-4 flex items-center justify-between rounded-lg bg-emerald-500/10 px-4 py-2 text-xs text-emerald-500">
          <span>{msg}</span>
          <Link to="/challans" className="underline font-bold">Open Delivery Challans →</Link>
        </div>
      )}

      <div className="card overflow-x-auto">
        <table className="w-full text-left text-sm">
          <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
            <tr>
              <th className="px-4 py-3">SO No</th>
              <th className="px-4 py-3">Customer PO</th>
              <th className="px-4 py-3">Customer</th>
              <th className="px-4 py-3">Delivery Date</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Dispatch</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
            {orders.map((so) => (
              <tr key={so.id}>
                <td className="px-4 py-2.5 font-mono text-xs font-bold text-brand-700 dark:text-cyan-400">{so.so_number}</td>
                <td className="px-4 py-2.5 text-xs">{so.customer_po_no || "—"}</td>
                <td className="px-4 py-2.5 font-medium">{so.parties?.company_name || "—"}</td>
                <td className="px-4 py-2.5 text-xs">{so.delivery_date || "—"}</td>
                <td className="px-4 py-2.5">
                  <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                    so.status === "COMPLETED" ? "bg-emerald-500/15 text-emerald-500" :
                    so.status === "PARTIAL_DELIVERED" ? "bg-amber-500/15 text-amber-500" : "bg-blue-500/15 text-blue-500"
                  }`}>
                    {so.status}
                  </span>
                </td>
                <td className="px-4 py-2.5 text-right">
                  {so.status !== "COMPLETED" && so.status !== "CANCELLED" && (
                    <button onClick={() => openDeliver(so)} className="btn-primary !py-1.5 !px-3 !text-xs">
                      <Truck className="h-3.5 w-3.5" /> Issue DC
                    </button>
                  )}
                </td>
              </tr>
            ))}
            {orders.length === 0 && (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No sales orders yet.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {showCreate && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <form onSubmit={createSo} className="card w-full max-w-lg p-6 space-y-4">
            <h2 className="text-lg font-bold">New Sales / Supply Order</h2>
            <select required className="input-base" value={customerId} onChange={(e) => setCustomerId(e.target.value)}>
              <option value="">— Select Customer —</option>
              {customers.map((c) => <option key={c.id} value={c.id}>{c.company_name}</option>)}
            </select>
            <div className="grid grid-cols-2 gap-3">
              <input className="input-base" placeholder="Customer PO No" value={customerPo} onChange={(e) => setCustomerPo(e.target.value)} />
              <input type="date" className="input-base" value={deliveryDate} onChange={(e) => setDeliveryDate(e.target.value)} />
            </div>
            <select required className="input-base" value={itemId} onChange={(e) => setItemId(e.target.value)}>
              <option value="">— Select Item —</option>
              {items.map((i) => <option key={i.id} value={i.id}>{i.part_number} — {i.name} (Stock: {i.current_stock})</option>)}
            </select>
            <input type="number" step="0.001" min="0.001" required className="input-base" placeholder="Ordered Qty" value={qty} onChange={(e) => setQty(e.target.value)} />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setShowCreate(false)} className="btn-secondary">Cancel</button>
              <button type="submit" className="btn-primary">Create Sales Order</button>
            </div>
          </form>
        </div>
      )}

      {deliverSo && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="card w-full max-w-2xl p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-bold">Issue DC for {deliverSo.so_number}</h2>
              <button onClick={() => setDeliverSo(null)}><X className="h-5 w-5" /></button>
            </div>
            <input className="input-base" placeholder="Receiver Name" value={receiverName} onChange={(e) => setReceiverName(e.target.value)} />
            <div className="divide-y divide-slate-200 dark:divide-slate-800">
              {soLines.map((l) => (
                <div key={l.id} className="flex items-center justify-between gap-4 py-2 text-xs">
                  <div>
                    <p className="font-mono font-semibold">{l.items?.part_number}</p>
                    <p className="text-slate-500">
                      Ordered: {l.ordered_qty} · Delivered: {l.delivered_qty} · Stock: {l.items?.current_stock ?? 0}
                    </p>
                  </div>
                  <input
                    type="number"
                    step="0.001"
                    min="0"
                    className="input-base !w-28"
                    value={shipQtyMap[l.id] || "0"}
                    onChange={(e) => setShipQtyMap({ ...shipQtyMap, [l.id]: e.target.value })}
                  />
                </div>
              ))}
            </div>
            <div className="flex justify-end gap-2">
              <button onClick={() => setDeliverSo(null)} className="btn-secondary">Cancel</button>
              <button onClick={submitDeliver} className="btn-primary">Issue DC & Debit Stock</button>
            </div>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
