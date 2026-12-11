import { useEffect, useMemo, useRef, useState } from 'react';
import { LoaderCircle, Plus, Trash2 } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { formatPeso } from '@shared/utils/formatters.js';
import { billingUnit, formatKgValue, normalizeBillingType, previewOrderTotal, quantityInputRules } from '@shared/utils/orderPricing.js';
import { buildUpdateOrderPayload } from '@shared/utils/orderActions.js';

const fieldClass = 'mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30';
const validDecimal = (value, max) => /^\d+(\.\d{1,2})?$/.test(value) && Number(value) > 0 && Number(value) <= max;

export default function EditOrderForm({ order, invoice, onSaved, formId, onStateChange }) {
  const [services, setServices] = useState([]);
  const [addOns, setAddOns] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [customerName, setCustomerName] = useState(order?.customerName || '');
  const [mobile, setMobile] = useState(order?.mobile || '');
  const [serviceId, setServiceId] = useState(order?.serviceId || '');
  const [quantity, setQuantity] = useState(order?.quantity ?? order?.kilos ?? '');
  const [actualWeightKg, setActualWeightKg] = useState(order?.actualWeightKg ?? '');
  const [rows, setRows] = useState((invoice?.addOns || []).map((line) => ({ addOnId: line.id, quantity: String(line.quantity) })));
  const [notes, setNotes] = useState(order?.notes || '');
  const initialRef = useRef(null);
  if (!initialRef.current) {
    initialRef.current = {
      customerName: order?.customerName || '',
      mobile: order?.mobile || '',
      serviceId: order?.serviceId || '',
      quantity: String(order?.quantity ?? order?.kilos ?? ''),
      actualWeightKg: String(order?.actualWeightKg ?? ''),
      rows: JSON.stringify((invoice?.addOns || []).map((line) => ({ addOnId: line.id, quantity: String(line.quantity) }))),
      notes: order?.notes || '',
    };
  }

  useEffect(() => {
    let active = true;
    Promise.all([api.get('/api/shops/services'), api.get('/api/shops/add-ons')])
      .then(([serviceResult, addOnResult]) => {
        if (!active) return;
        setServices(Array.isArray(serviceResult.data) ? serviceResult.data.filter((item) => item.active || item.id === order?.serviceId) : []);
        setAddOns(Array.isArray(addOnResult.data) ? addOnResult.data.filter((item) => item.active) : []);
      })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason, 'Catalogs could not be loaded.')); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [order?.serviceId]);

  const service = useMemo(() => services.find((item) => item.id === serviceId), [services, serviceId]);
  const rules = quantityInputRules(service || { billingType: order?.billingType, unit: order?.quantityUnit || order?.unit });
  const type = normalizeBillingType(service || { billingType: order?.billingType, unit: order?.quantityUnit || order?.unit });
  const cleanRows = rows.filter((row) => row.addOnId && row.quantity !== '').map((row) => ({ addOnId: row.addOnId, quantity: Number(row.quantity) }));
  const estimate = useMemo(() => previewOrderTotal(service, rules.fixedQuantity ?? quantity, cleanRows, addOns), [service, rules.fixedQuantity, quantity, cleanRows, addOns]);
  const serviceCapacityKg = Number(service?.capacityKg) > 0 ? Number(service.capacityKg) : 0;
  const capacityExceeded = type === 'PER_LOAD' && Number(actualWeightKg) > 0 && serviceCapacityKg > 0 && Number(actualWeightKg) > Number(quantity || 0) * serviceCapacityKg;
  const quantityValid = !service ? false : rules.fixedQuantity != null || (type === 'PER_KG' ? validDecimal(String(quantity), 999.99) : /^\d+$/.test(String(quantity)) && Number(quantity) >= 1 && Number(quantity) <= 999);
  const actualWeightValid = !actualWeightKg || validDecimal(String(actualWeightKg), 999.99);
  const addOnsValid = rows.every((row) => !row.addOnId || (/^\d+$/.test(row.quantity) && Number(row.quantity) >= 1 && Number(row.quantity) <= 999));
  const serviceInactive = Boolean(order?.serviceId && serviceId === order.serviceId && service && service.active === false);
  const canSubmit = !busy && customerName.trim() && mobile.trim() && serviceId && quantityValid && actualWeightValid && !capacityExceeded && addOnsValid && !serviceInactive;
  const initial = initialRef.current;
  const dirty = customerName !== initial.customerName
    || mobile !== initial.mobile
    || serviceId !== initial.serviceId
    || String(quantity) !== initial.quantity
    || String(actualWeightKg) !== initial.actualWeightKg
    || JSON.stringify(rows) !== initial.rows
    || notes !== initial.notes;

  useEffect(() => {
    onStateChange?.({ busy, canSubmit, dirty, error });
  }, [busy, canSubmit, dirty, error, onStateChange]);

  const submit = async (event) => {
    event.preventDefault();
    if (!canSubmit) return;
    setBusy(true);
    setError('');
    try {
      const payload = buildUpdateOrderPayload({
        customerName, mobile, serviceId,
        quantity: rules.fixedQuantity ?? quantity,
        actualWeightKg: type === 'PER_LOAD' ? actualWeightKg : '',
        addOns: cleanRows,
        notes,
      });
      const { data } = await api.patch(`/api/shops/orders/${encodeURIComponent(order.id)}`, payload);
      onSaved?.(data);
    } catch (reason) {
      setError(apiErrorMessage(reason, 'The order could not be saved.'));
    } finally {
      setBusy(false);
    }
  };

  if (loading) return <div role="status" className="flex min-h-32 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />Loading catalog…</div>;

  return <form id={formId} onSubmit={submit} className="space-y-5">
    {serviceInactive && <p role="alert" className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">The current service is inactive. Choose an active service to save.</p>}
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="block text-sm font-medium text-slate-700">Customer name<input required maxLength={120} value={customerName} onChange={(event) => setCustomerName(event.target.value)} className={fieldClass} /></label>
      <label className="block text-sm font-medium text-slate-700">Mobile number<input required type="tel" maxLength={32} value={mobile} onChange={(event) => setMobile(event.target.value)} className={fieldClass} /></label>
    </div>
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="block text-sm font-medium text-slate-700">Service
        <select value={serviceId} onChange={(event) => { setServiceId(event.target.value); setQuantity(''); setActualWeightKg(''); }} className={fieldClass}>
          <option value="">Select service</option>
          {services.map((item) => <option key={item.id} value={item.id} disabled={item.active === false}>{item.name} — {formatPeso(item.pricePerUnit)} / {billingUnit(normalizeBillingType(item))}{item.active === false ? ' (inactive)' : ''}</option>)}
        </select>
      </label>
      {rules.fixedQuantity != null ? <div className="rounded-xl border border-slate-200 bg-slate-50 p-3"><p className="text-sm font-medium text-slate-700">Flat rate quantity</p><p className="mt-1 text-sm text-slate-600">Fixed at 1</p></div> : <label className="block text-sm font-medium text-slate-700">{rules.label}<input required type="number" min={rules.min} max={rules.max} step={rules.step} value={quantity} onChange={(event) => setQuantity(event.target.value)} className={fieldClass} /></label>}
      {type === 'PER_LOAD' && <label className="block text-sm font-medium text-slate-700">Actual weight (kg) <span className="font-normal text-slate-400">(optional)</span><input type="number" min="0.01" max="999.99" step="0.01" value={actualWeightKg} onChange={(event) => setActualWeightKg(event.target.value)} className={fieldClass} /></label>}
    </div>
    {capacityExceeded && <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">Actual weight is above the selected service capacity ({Number(quantity || 0) * serviceCapacityKg} kg).</p>}
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3"><h3 className="text-sm font-semibold text-ink">Add-ons</h3><button type="button" onClick={() => setRows((current) => [...current, { addOnId: '', quantity: '1' }])} disabled={!addOns.length} className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-50"><Plus size={15} />Add item</button></div>
      {!rows.length ? <p className="mt-2 rounded-xl bg-slate-50 p-3 text-sm text-slate-500">No add-ons on this order.</p>
        : <div className="mt-2 space-y-3">{rows.map((row, index) => <div key={index} className="grid grid-cols-[minmax(0,1fr)_minmax(88px,120px)_auto] items-start gap-3 rounded-xl border border-slate-200 p-3">
          <label className="block min-w-0 text-sm font-medium text-slate-700">Add-on<select value={row.addOnId} onChange={(event) => setRows((current) => current.map((line, i) => i === index ? { ...line, addOnId: event.target.value } : line))} className={fieldClass}><option value="">Select item</option>{addOns.map((addOn) => <option key={addOn.id} value={addOn.id}>{addOn.itemName} — {formatPeso(addOn.addOnPrice)} / {addOn.unit}</option>)}</select></label>
          <label className="block min-w-0 text-sm font-medium text-slate-700">Quantity<input required={Boolean(row.addOnId)} type="number" min="1" max="999" step="1" value={row.quantity} onChange={(event) => setRows((current) => current.map((line, i) => i === index ? { ...line, quantity: event.target.value } : line))} className={fieldClass} /></label>
          <button type="button" aria-label={`Remove add-on row ${index + 1}`} onClick={() => setRows((current) => current.filter((_, i) => i !== index))} className="mt-[1.875rem] grid h-10 w-10 shrink-0 place-items-center rounded-lg border border-rose-200 text-rose-700"><Trash2 size={16} /></button>
        </div>)}</div>}
    </div>
    <label className="block text-sm font-medium text-slate-700">Notes <span className="font-normal text-slate-400">(optional)</span><textarea maxLength={1000} rows={3} value={notes} onChange={(event) => setNotes(event.target.value)} className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-3 text-sm" /></label>
    <div className="rounded-2xl border border-brand-100 bg-brand-50/70 px-4 py-3">
      <div><p className="text-xs font-semibold uppercase tracking-wide text-brand-800">Recalculated total</p><p className="mt-1 text-lg font-semibold text-ink">{formatPeso(estimate.total)}</p><p className="text-xs text-slate-500">The server recalculates from current catalog prices.{service?.minimumKg ? ` Minimum ${formatKgValue(service.minimumKg)} kg applies.` : ''}</p></div>
    </div>
  </form>;
}
