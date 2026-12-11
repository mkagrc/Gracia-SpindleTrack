import { useEffect, useMemo, useState } from 'react';
import { Check, LoaderCircle, Pencil, Plus, Power, Search, X } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import Toast from '@shared/components/Toast.jsx';
import { formatPeso } from '@shared/utils/formatters.js';
import { capacityLabel, minimumLabel, normalizeBillingType, billingUnit } from '@shared/utils/orderPricing.js';
import { Card, FilterChips, PageHeader, PillTabs } from '@shared/components/BentoUI.jsx';

const categories = ['Wash', 'Dry', 'Fold', 'Wash-Dry-Fold', 'Full service', 'Heavy items', 'Self-service', 'Other'];
const billingTypes = ['PER_KG', 'PER_LOAD', 'PER_PIECE', 'FLAT'];
const addOnCategories = ['Detergent', 'Fabric conditioner', 'Bleach', 'Other'];
const units = ['piece', 'sachet', 'scoop', 'ml'];
const input = 'mt-1.5 min-h-11 w-full rounded-xl border border-slate-300 bg-white px-3.5 text-sm outline-none transition focus:border-brand focus:ring-4 focus:ring-brand-light/30';
const blankService = { name: '', category: 'Wash', billingType: 'PER_KG', pricePerUnit: '', capacityKg: '', minimumKg: '', notes: '', active: true };
const blankAddOn = { itemName: '', category: 'Detergent', unit: 'piece', addOnPrice: '', stockOnHand: '', stockDeductionPerUnit: '1', trackStock: false, active: true, notes: '' };

const billingLabel = (value) => ({ PER_KG: 'Per kg', PER_LOAD: 'Per load', PER_PIECE: 'Per piece', FLAT: 'Flat' })[value] || value;
const hasAtMostTwoDecimals = (raw) => /^\d+(\.\d{1,2})?$/.test(String(raw).trim());
function validateServiceNumbers(form) {
  const errors = {};
  if (form.billingType === 'PER_LOAD') {
    const raw = form.capacityKg === '' || form.capacityKg == null ? null : Number(form.capacityKg);
    if (raw == null || !Number.isFinite(raw) || raw <= 0) {
      errors.capacityKg = 'Capacity per load (kg) is required and must be greater than 0.';
    } else if (raw > 100 || !hasAtMostTwoDecimals(form.capacityKg)) {
      errors.capacityKg = 'Capacity per load (kg) must be greater than 0, no more than 100, and have at most 2 decimal places.';
    }
  }
  if (form.billingType === 'PER_KG') {
    const raw = form.minimumKg === '' || form.minimumKg == null ? null : Number(form.minimumKg);
    if (raw == null || !Number.isFinite(raw) || raw <= 0) {
      errors.minimumKg = 'Minimum chargeable weight (kg) is required and must be greater than 0.';
    } else if (raw > 999.99 || !hasAtMostTwoDecimals(form.minimumKg)) {
      errors.minimumKg = 'Minimum chargeable weight (kg) must be greater than 0, no more than 999.99, and have at most 2 decimal places.';
    }
  }
  return errors;
}
function State({ active }) {
  return <span className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-1 text-xs font-semibold ${active ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}><span className={`h-1.5 w-1.5 rounded-full ${active ? 'bg-emerald-500' : 'bg-slate-400'}`} aria-hidden="true" />{active ? 'Active' : 'Inactive'}</span>;
}
function EmptyTable({ label, onAdd }) {
  return <div className="rounded-2xl border border-dashed border-slate-200 bg-slate-50 px-5 py-10 text-center"><p className="text-sm text-slate-500">No {label.toLowerCase()} match your filters.</p>{onAdd && <button type="button" onClick={onAdd} className="btn-primary mt-4 min-h-10 px-4 text-sm"><Plus size={16} />Add {label.toLowerCase().replace(/s$/, '')}</button>}</div>;
}
function SearchToolbar({ query, setQuery, status, setStatus, category, setCategory, categories, onAdd, label }) {
  return (
    <div className="mb-4 flex flex-col gap-3 rounded-2xl border border-line bg-slate-50/70 p-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <label className="relative block min-w-0 flex-1 sm:max-w-sm">
          <span className="sr-only">Search {label.toLowerCase()}</span>
          <Search size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" aria-hidden="true" />
          <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder={`Search ${label.toLowerCase()}\u2026`} className="field-input bg-white pl-9" />
        </label>
        <select aria-label={`${label} category`} value={category} onChange={(event) => setCategory(event.target.value)} className="field-input w-auto min-w-[150px]"><option value="ALL">All categories</option>{categories.map((item) => <option key={item} value={item}>{item}</option>)}</select>
        <button type="button" onClick={onAdd} className="owner-gradient ml-auto inline-flex min-h-10 items-center gap-2 rounded-xl px-4 text-sm font-semibold text-white shadow-sm transition hover:brightness-110"><Plus size={16} />Add {label === 'Services' ? 'service' : 'add-on'}</button>
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <span className="pr-1 text-[11px] font-bold uppercase tracking-wide text-slate-400">Status</span>
        <FilterChips
          ariaLabel={`${label} status`}
          value={status}
          onChange={setStatus}
          items={[{ value: 'ALL', label: 'All' }, { value: 'ACTIVE', label: 'Active' }, { value: 'INACTIVE', label: 'Inactive' }]}
        />
      </div>
    </div>
  );
}
function CatalogModal({ title, description, children, onClose, confirmOpen, wide = false }) {
  useEffect(() => {
    const handleKeyDown = (event) => { if (event.key === 'Escape' && !confirmOpen) { event.preventDefault(); onClose(); } };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [confirmOpen, onClose]);
  return <div className="modal-backdrop fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-4 sm:items-center" onClick={(event) => { if (event.target === event.currentTarget && !confirmOpen) onClose(); }}><section role="dialog" aria-modal="true" className={`modal-panel flex max-h-[90vh] w-full flex-col rounded-3xl bg-white shadow-2xl ${wide ? 'max-w-3xl' : 'max-w-2xl'}`}><header className="flex shrink-0 items-start justify-between gap-4 border-b border-slate-100 px-5 py-4 sm:px-6"><div><h2 className="text-lg font-semibold text-ink">{title}</h2><p className="mt-1 text-xs text-slate-500">{description}</p></div><button type="button" onClick={onClose} aria-label="Close form" className="btn-ghost h-9 w-9 shrink-0 rounded-xl"><X size={18} /></button></header><div className="min-h-0 overflow-y-auto px-5 py-5 sm:px-6">{children}</div></section></div>;
}
function ModalActions({ busy, editing, onCancel }) {
  return <div className="flex flex-wrap justify-end gap-2 border-t border-slate-100 pt-4"><button type="button" disabled={busy} onClick={onCancel} className="btn-secondary min-h-11">Cancel</button><button type="submit" disabled={busy} className="btn-primary min-h-11">{busy ? <LoaderCircle size={16} className="animate-spin" /> : editing ? <Check size={16} /> : <Plus size={16} />}{editing ? 'Save changes' : 'Add'}</button></div>;
}
function FieldError({ id, children }) {
  return children ? <p id={id} role="alert" className="mt-1.5 text-xs font-semibold text-red-700">{children}</p> : null;
}
function ServiceForm({ value, setValue, editing, busy, onSubmit, onCancel, fieldErrors = {}, formError = '' }) {
  const set = (key) => (event) => setValue((old) => ({ ...old, [key]: event.target.value }));
  const setBilling = (event) => {
    const billingType = event.target.value;
    setValue((old) => ({
      ...old,
      billingType,
      capacityKg: billingType === 'PER_LOAD' ? old.capacityKg : '',
      minimumKg: billingType === 'PER_KG' ? old.minimumKg : '',
    }));
  };
  return <form onSubmit={onSubmit} className="space-y-4">
    <label className="block text-sm font-medium text-slate-700">Name<input required maxLength={80} value={value.name} onChange={set('name')} className={input} /></label>
    <div className="grid gap-4 sm:grid-cols-2">
      <label className="block text-sm font-medium text-slate-700">Category<select value={value.category} onChange={set('category')} className={input}>{categories.map((item) => <option key={item}>{item}</option>)}</select></label>
      <label className="block text-sm font-medium text-slate-700">Billing type<select value={value.billingType} onChange={setBilling} className={input}>{billingTypes.map((item) => <option key={item}>{item}</option>)}</select></label>
    </div>
    <label className="block text-sm font-medium text-slate-700">Price (PHP, {value.billingType === 'FLAT' ? 'flat rate' : `per ${billingUnit(value.billingType)}`})<input required type="number" min="0" max="100000" step="0.01" value={value.pricePerUnit} onChange={set('pricePerUnit')} className={input} /></label>
    {value.billingType === 'PER_LOAD' && <div>
      <label className="block text-sm font-medium text-slate-700">Capacity (kg per load)<input type="number" min="0.01" max="100" step="0.01" inputMode="decimal" value={value.capacityKg} onChange={set('capacityKg')} aria-invalid={fieldErrors.capacityKg ? 'true' : undefined} aria-describedby={fieldErrors.capacityKg ? 'service-capacity-error' : 'service-capacity-help'} className={input} /></label>
      <p id="service-capacity-help" className="mt-1.5 text-xs text-slate-500">Approximate weight one load can hold. Shown to staff and customers.</p>
      <FieldError id="service-capacity-error">{fieldErrors.capacityKg}</FieldError>
    </div>}
    {value.billingType === 'PER_KG' && <div>
      <label className="block text-sm font-medium text-slate-700">Minimum chargeable weight (kg)<input type="number" min="0.01" max="999.99" step="0.01" inputMode="decimal" value={value.minimumKg} onChange={set('minimumKg')} aria-invalid={fieldErrors.minimumKg ? 'true' : undefined} aria-describedby={fieldErrors.minimumKg ? 'service-minimum-error' : 'service-minimum-help'} className={input} /></label>
      <p id="service-minimum-help" className="mt-1.5 text-xs text-slate-500">Orders below this weight are charged as this minimum.</p>
      <FieldError id="service-minimum-error">{fieldErrors.minimumKg}</FieldError>
    </div>}
    <label className="block text-sm font-medium text-slate-700">Notes<textarea maxLength={300} rows={3} value={value.notes} onChange={set('notes')} className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>
    {editing && <label className="flex items-center gap-2 text-sm font-medium text-slate-700"><input type="checkbox" checked={value.active} onChange={(event) => setValue((old) => ({ ...old, active: event.target.checked }))} />Active</label>}
    {formError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{formError}</div>}
    <ModalActions busy={busy} editing={editing} onCancel={onCancel} />
  </form>;
}
function AddOnForm({ value, setValue, editing, busy, onSubmit, onCancel, formError = '' }) {
  const set = (key) => (event) => setValue((old) => ({ ...old, [key]: event.target.value }));
  return <form onSubmit={onSubmit} className="space-y-4"><label className="block text-sm font-medium text-slate-700">Name<input required maxLength={80} value={value.itemName} onChange={set('itemName')} className={input} /></label><div className="grid gap-4 sm:grid-cols-2"><label className="block text-sm font-medium text-slate-700">Category<select value={value.category} onChange={set('category')} className={input}>{addOnCategories.map((item) => <option key={item}>{item}</option>)}</select></label><label className="block text-sm font-medium text-slate-700">Unit<select value={value.unit} onChange={set('unit')} className={input}>{units.map((item) => <option key={item}>{item}</option>)}</select></label></div><label className="block text-sm font-medium text-slate-700">Price (PHP)<input required type="number" min="0" max="100000" step="0.01" value={value.addOnPrice} onChange={set('addOnPrice')} className={input} /></label><label className="flex items-center gap-2 text-sm font-medium text-slate-700"><input type="checkbox" checked={value.trackStock} onChange={(event) => setValue((old) => ({ ...old, trackStock: event.target.checked }))} />Track stock</label>{value.trackStock && <div className="grid gap-4 sm:grid-cols-2"><label className="block text-sm font-medium text-slate-700">Stock on hand<input required type="number" min="0" max="999999" step="1" value={value.stockOnHand} onChange={set('stockOnHand')} className={input} /></label><label className="block text-sm font-medium text-slate-700">Stock deducted per order unit<input required type="number" min="1" max="999999" step="1" value={value.stockDeductionPerUnit} onChange={set('stockDeductionPerUnit')} className={input} /></label></div>}<label className="block text-sm font-medium text-slate-700">Notes<textarea maxLength={300} rows={3} value={value.notes} onChange={set('notes')} className="mt-1.5 w-full rounded-xl border border-slate-300 px-3.5 py-3 text-sm outline-none focus:border-brand focus:ring-4 focus:ring-brand-light/30" /></label>{editing && <label className="flex items-center gap-2 text-sm font-medium text-slate-700"><input type="checkbox" checked={value.active} onChange={(event) => setValue((old) => ({ ...old, active: event.target.checked }))} />Active</label>}{formError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{formError}</div>}<ModalActions busy={busy} editing={editing} onCancel={onCancel} /></form>;
}

function CatalogWorkspace({ embedded = false, initialTab = 'services' }) {
  const [tab, setTab] = useState(initialTab);
  const [services, setServices] = useState([]); const [addOns, setAddOns] = useState([]);
  const [loading, setLoading] = useState(true); const [busy, setBusy] = useState(false); const [error, setError] = useState(''); const [reload, setReload] = useState(0); const [toast, setToast] = useState(null);
  const [query, setQuery] = useState(''); const [status, setStatus] = useState('ALL'); const [category, setCategory] = useState('ALL');
  const [formKind, setFormKind] = useState(null); const [editing, setEditing] = useState(null); const [form, setForm] = useState(blankService); const [origin, setOrigin] = useState(blankService); const [confirmDiscard, setConfirmDiscard] = useState(false); const [confirmToggle, setConfirmToggle] = useState(null);
  const [formError, setFormError] = useState(''); const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => { let active = true; setLoading(true); setError(''); Promise.all([api.get('/api/shops/services'), api.get('/api/shops/add-ons')]).then(([serviceResult, addOnResult]) => { if (!active) return; setServices(Array.isArray(serviceResult.data) ? serviceResult.data : []); setAddOns(Array.isArray(addOnResult.data) ? addOnResult.data : []); }).catch((reason) => { if (active) setError(apiErrorMessage(reason, 'Catalog could not be loaded.')); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  useEffect(() => { setQuery(''); setStatus('ALL'); setCategory('ALL'); }, [tab]);

  const rows = tab === 'services' ? services : addOns;
  const rowCategories = useMemo(() => [...new Set(rows.map((row) => row.category).filter(Boolean))].sort(), [rows]);
  const filtered = useMemo(() => rows.filter((row) => { const name = tab === 'services' ? row.name : row.itemName; const matchesQuery = !query.trim() || `${name || ''} ${row.notes || ''} ${row.category || ''}`.toLowerCase().includes(query.trim().toLowerCase()); const matchesStatus = status === 'ALL' || (status === 'ACTIVE' ? row.active : !row.active); const matchesCategory = category === 'ALL' || row.category === category; return matchesQuery && matchesStatus && matchesCategory; }), [rows, query, status, category, tab]);
  const openCreate = (kind) => { const next = kind === 'services' ? { ...blankService } : { ...blankAddOn }; setFormKind(kind); setEditing(null); setForm(next); setOrigin(next); setConfirmDiscard(false); setFormError(''); setFieldErrors({}); };
  const openEdit = (kind, row) => { const next = kind === 'services' ? { name: row.name || '', category: row.category || 'Other', billingType: normalizeBillingType(row), pricePerUnit: String(row.pricePerUnit ?? 0), capacityKg: row.capacityKg ?? '', minimumKg: row.minimumKg ?? '', notes: row.notes || '', active: Boolean(row.active) } : { itemName: row.itemName || '', category: row.category || 'Other', unit: row.unit || 'piece', addOnPrice: String(row.addOnPrice ?? 0), stockOnHand: row.stockOnHand ?? '', stockDeductionPerUnit: String(row.stockDeductionPerUnit ?? 1), trackStock: Boolean(row.trackStock), active: Boolean(row.active), notes: row.notes || '' }; setFormKind(kind); setEditing(row.id); setForm(next); setOrigin(next); setConfirmDiscard(false); setFormError(''); setFieldErrors({}); };
  const closeForm = () => { const dirty = JSON.stringify(form) !== JSON.stringify(origin); if (busy) return; if (dirty) setConfirmDiscard(true); else { setFormKind(null); setFormError(''); setFieldErrors({}); } };
  const submitService = async (event) => { event.preventDefault(); setFormError(''); setFieldErrors({}); const errors = validateServiceNumbers(form); if (Object.keys(errors).length) { setFieldErrors(errors); return; } setBusy(true); setError(''); const payload = { name: form.name.trim(), category: form.category, billingType: form.billingType, pricePerUnit: Number(form.pricePerUnit), ...(form.billingType === 'PER_LOAD' && form.capacityKg !== '' ? { capacityKg: Number(form.capacityKg) } : {}), ...(form.billingType === 'PER_KG' && form.minimumKg !== '' ? { minimumKg: Number(form.minimumKg) } : {}), notes: form.notes.trim(), active: Boolean(form.active) }; try { if (editing) await api.put(`/api/shops/services/${encodeURIComponent(editing)}`, payload); else await api.post('/api/shops/services', payload); setToast({ type: 'success', message: editing ? 'Service updated.' : 'Service created.' }); setFormKind(null); setReload((value) => value + 1); } catch (reason) { const message = apiErrorMessage(reason); if (/Capacity per load/i.test(message)) setFieldErrors({ capacityKg: message }); else if (/Minimum chargeable weight/i.test(message)) setFieldErrors({ minimumKg: message }); else setFormError(message); } finally { setBusy(false); } };
  const submitAddOn = async (event) => { event.preventDefault(); setFormError(''); setBusy(true); setError(''); const payload = { itemName: form.itemName.trim(), category: form.category, unit: form.unit, addOnPrice: Number(form.addOnPrice), ...(form.stockOnHand === '' ? {} : { stockOnHand: Number(form.stockOnHand) }), stockDeductionPerUnit: Number(form.stockDeductionPerUnit || 1), trackStock: form.trackStock, active: Boolean(form.active), notes: form.notes.trim() }; try { if (editing) await api.put(`/api/shops/add-ons/${encodeURIComponent(editing)}`, payload); else await api.post('/api/shops/add-ons', payload); setToast({ type: 'success', message: editing ? 'Add-on updated.' : 'Add-on created.' }); setFormKind(null); setReload((value) => value + 1); } catch (reason) { setFormError(apiErrorMessage(reason)); } finally { setBusy(false); } };
  const toggle = async () => { if (!confirmToggle) return; setBusy(true); try { const kind = confirmToggle.kind; const row = confirmToggle.row; const base = kind === 'services' ? '/api/shops/services' : '/api/shops/add-ons'; await api.post(`${base}/${encodeURIComponent(row.id)}/${row.active ? 'deactivate' : 'activate'}`); setConfirmToggle(null); setToast({ type: 'success', message: `${kind === 'services' ? 'Service' : 'Add-on'} ${row.active ? 'deactivated' : 'activated'}.` }); setReload((value) => value + 1); } catch (reason) { setError(apiErrorMessage(reason)); } finally { setBusy(false); } };
  const nameFor = (row) => tab === 'services' ? row.name : row.itemName;
  const notesFor = (row) => row.notes || '—';
  const formatStock = (row) => row.trackStock ? `${row.stockOnHand ?? '—'}${row.stockDeductionPerUnit ? ` · −${row.stockDeductionPerUnit}/unit` : ''}` : 'Not tracked';

  const actionButtons = (kind, row) => (
    <div className="flex flex-wrap justify-end gap-2">
      <button type="button" onClick={() => openEdit(kind, row)} className="interactive-base inline-flex min-h-8 items-center gap-1.5 whitespace-nowrap rounded-full border border-line bg-white px-3 text-xs font-semibold text-slate-700 hover:border-brand-200 hover:text-brand-800"><Pencil size={13} />Edit</button>
      <button type="button" onClick={() => setConfirmToggle({ kind, row })} className={`interactive-base inline-flex min-h-8 items-center gap-1.5 whitespace-nowrap rounded-full border bg-white px-3 text-xs font-semibold ${row.active ? 'border-rose-200 text-rose-700 hover:bg-rose-50' : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'}`}><Power size={13} />{row.active ? 'Deactivate' : 'Activate'}</button>
    </div>
  );
  const table = tab === 'services' ? (
    <>
      <div className="hidden max-h-[65vh] overflow-auto rounded-2xl border border-line sm:block">
        <table className="data-table min-w-[900px]">
          <caption className="sr-only">Managed services</caption>
          <thead className="sticky top-0 z-10 bg-white shadow-[0_1px_0_0_rgba(15,23,42,0.08)]">
            <tr className="border-b border-line">
              <th scope="col" className="px-5 py-3">Name</th>
              <th scope="col" className="px-4 py-3">Category</th>
              <th scope="col" className="px-4 py-3">Billing</th>
              <th scope="col" className="px-4 py-3">Price</th>
              <th scope="col" className="px-4 py-3">Minimum / Capacity</th>
              <th scope="col" className="px-4 py-3">Status</th>
              <th scope="col" className="px-5 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-line/70">
            {filtered.map((row) => {
              const type = normalizeBillingType(row);
              return (
                <tr key={row.id} className="group">
                  <td className="max-w-[260px] px-5 py-3.5">
                    <p className="truncate font-semibold text-ink" title={nameFor(row)}>{nameFor(row)}</p>
                    <p className="mt-0.5 truncate text-xs text-slate-500">{notesFor(row)}</p>
                  </td>
                  <td className="px-4 py-3.5 text-sm text-slate-600">{row.category || 'Other'}</td>
                  <td className="px-4 py-3.5"><span className="tag">{billingLabel(type)}</span></td>
                  <td className="whitespace-nowrap px-4 py-3.5 text-sm font-semibold tabular-nums text-ink">{formatPeso(row.pricePerUnit)}{type === 'FLAT' ? '' : <span className="font-normal text-slate-400"> / {billingUnit(type)}</span>}</td>
                  <td className="whitespace-nowrap px-4 py-3.5 text-sm text-slate-600">{type === 'PER_KG' ? minimumLabel(row.minimumKg) : type === 'PER_LOAD' ? capacityLabel(row.capacityKg) : '\u2014'}</td>
                  <td className="px-4 py-3.5"><State active={row.active} /></td>
                  <td className="px-5 py-3.5">{actionButtons('services', row)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div className="max-h-[65vh] space-y-3 overflow-y-auto sm:hidden">
        {filtered.map((row) => (
          <article key={row.id} className="rounded-2xl border border-line bg-white p-4">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0"><p className="font-semibold text-ink" title={nameFor(row)}>{nameFor(row)}</p><p className="mt-1 line-clamp-2 text-xs text-slate-500" title={notesFor(row)}>{notesFor(row)}</p></div>
              <State active={row.active} />
            </div>
            <dl className="mt-4 grid grid-cols-2 gap-3 text-xs">
              <div><dt className="text-slate-400">Category</dt><dd className="mt-1 text-slate-700">{row.category || 'Other'}</dd></div>
              <div><dt className="text-slate-400">Billing</dt><dd className="mt-1 text-slate-700">{billingLabel(normalizeBillingType(row))}</dd></div>
              <div><dt className="text-slate-400">Price</dt><dd className="mt-1 font-semibold text-ink">{formatPeso(row.pricePerUnit)}</dd></div>
              <div><dt className="text-slate-400">Minimum / Capacity</dt><dd className="mt-1 text-slate-700">{normalizeBillingType(row) === 'PER_KG' ? minimumLabel(row.minimumKg) : normalizeBillingType(row) === 'PER_LOAD' ? capacityLabel(row.capacityKg) : '\u2014'}</dd></div>
            </dl>
            <div className="mt-4">{actionButtons('services', row)}</div>
          </article>
        ))}
      </div>
    </>
  ) : (
    <>
      <div className="hidden max-h-[65vh] overflow-auto rounded-2xl border border-line sm:block">
        <table className="data-table min-w-[900px]">
          <caption className="sr-only">Managed add-ons</caption>
          <thead className="sticky top-0 z-10 bg-white shadow-[0_1px_0_0_rgba(15,23,42,0.08)]">
            <tr className="border-b border-line">
              <th scope="col" className="px-5 py-3">Name</th>
              <th scope="col" className="px-4 py-3">Category</th>
              <th scope="col" className="px-4 py-3">Billing</th>
              <th scope="col" className="px-4 py-3">Price</th>
              <th scope="col" className="px-4 py-3">Stock</th>
              <th scope="col" className="px-4 py-3">Status</th>
              <th scope="col" className="px-5 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-line/70">
            {filtered.map((row) => (
              <tr key={row.id} className="group">
                <td className="max-w-[260px] px-5 py-3.5">
                  <p className="truncate font-semibold text-ink" title={nameFor(row)}>{nameFor(row)}</p>
                  <p className="mt-0.5 truncate text-xs text-slate-500">{notesFor(row)}</p>
                </td>
                <td className="px-4 py-3.5 text-sm text-slate-600">{row.category || 'Other'}</td>
                <td className="px-4 py-3.5"><span className="tag">{row.unit}</span></td>
                <td className="whitespace-nowrap px-4 py-3.5 text-sm font-semibold tabular-nums text-ink">{formatPeso(row.addOnPrice)} <span className="font-normal text-slate-400">/ {row.unit}</span></td>
                <td className="px-4 py-3.5 text-xs text-slate-600">{formatStock(row)}</td>
                <td className="px-4 py-3.5"><State active={row.active} /></td>
                <td className="px-5 py-3.5">{actionButtons('add-ons', row)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="max-h-[65vh] space-y-3 overflow-y-auto sm:hidden">
        {filtered.map((row) => (
          <article key={row.id} className="rounded-2xl border border-line bg-white p-4">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0"><p className="font-semibold text-ink" title={nameFor(row)}>{nameFor(row)}</p><p className="mt-1 line-clamp-2 text-xs text-slate-500" title={notesFor(row)}>{notesFor(row)}</p></div>
              <State active={row.active} />
            </div>
            <dl className="mt-4 grid grid-cols-2 gap-3 text-xs">
              <div><dt className="text-slate-400">Category</dt><dd className="mt-1 text-slate-700">{row.category || 'Other'}</dd></div>
              <div><dt className="text-slate-400">Unit</dt><dd className="mt-1 text-slate-700">{row.unit}</dd></div>
              <div><dt className="text-slate-400">Price</dt><dd className="mt-1 font-semibold text-ink">{formatPeso(row.addOnPrice)}</dd></div>
              <div><dt className="text-slate-400">Stock</dt><dd className="mt-1 text-slate-700">{formatStock(row)}</dd></div>
            </dl>
            <div className="mt-4">{actionButtons('add-ons', row)}</div>
          </article>
        ))}
      </div>
    </>
  );

  const toolbar = <SearchToolbar query={query} setQuery={setQuery} status={status} setStatus={setStatus} category={category} setCategory={setCategory} categories={rowCategories} onAdd={() => openCreate(tab)} label={tab === 'services' ? 'Services' : 'Add-ons'} />;
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeader eyebrow="Owner workspace" title="Services and Add-ons" description="Manage services and separate add-ons with clear pricing, availability, and stock controls." />
    <Card>
      <PillTabs ariaLabel="Catalog sections" value={tab} onChange={setTab} items={[{ value: 'services', label: 'Services', count: services.length }, { value: 'add-ons', label: 'Add-ons', count: addOns.length }]} />
      <div className="mt-5">
        {error && <div role="alert" className="mb-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800">{error}</div>}
        {loading ? <div role="status" className="py-12 text-center text-sm text-slate-500"><LoaderCircle className="mx-auto mb-2 animate-spin" size={20} />Loading catalog…</div> : !filtered.length ? <>{toolbar}<EmptyTable label={tab === 'services' ? 'Services' : 'Add-ons'} onAdd={() => openCreate(tab)} /></> : <>{toolbar}{table}<p className="mt-3 text-xs text-slate-400">{filtered.length} total</p></>}
      </div>
    </Card>
    {formKind && <CatalogModal title={`${editing ? 'Edit' : 'Add'} ${formKind === 'services' ? 'service' : 'add-on'}`} description={formKind === 'services' ? 'Set pricing, billing, capacity, and customer-facing details.' : 'Set pricing, stock tracking, and customer-facing details.'} onClose={closeForm} confirmOpen={confirmDiscard} wide><div className="mb-4 rounded-xl bg-slate-50 px-3 py-2 text-xs text-slate-500">Fields marked by the browser as required must be completed before saving.</div>{formKind === 'services' ? <ServiceForm value={form} setValue={setForm} editing={Boolean(editing)} busy={busy} onSubmit={submitService} onCancel={closeForm} fieldErrors={fieldErrors} formError={formError} /> : <AddOnForm value={form} setValue={setForm} editing={Boolean(editing)} busy={busy} onSubmit={submitAddOn} onCancel={closeForm} formError={formError} />}</CatalogModal>}{confirmDiscard && <ConfirmDialog title="Discard unsaved changes?" message="Your catalog changes will be lost if you close this form." confirmLabel="Discard" cancelLabel="Keep editing" tone="danger" initialFocus="cancel" onConfirm={() => { setConfirmDiscard(false); setFormKind(null); setFormError(''); setFieldErrors({}); }} onCancel={() => setConfirmDiscard(false)} />}{confirmToggle && <ConfirmDialog title={`${confirmToggle.row.active ? 'Deactivate' : 'Activate'} ${confirmToggle.kind === 'services' ? 'service' : 'add-on'}?`} message={`${confirmToggle.row.active ? 'Hide' : 'Make available'} ${confirmToggle.kind === 'services' ? confirmToggle.row.name : confirmToggle.row.itemName} ${confirmToggle.row.active ? 'from' : 'to'} order selection?`} confirmLabel={confirmToggle.row.active ? 'Deactivate' : 'Activate'} cancelLabel="Cancel" tone={confirmToggle.row.active ? 'danger' : 'default'} loading={busy} onConfirm={toggle} onCancel={() => setConfirmToggle(null)} formatError={apiErrorMessage} />}</>;
}

export function OwnerServicesPage({ embedded = false }) { return <CatalogWorkspace embedded={embedded} initialTab="services" />; }
export function OwnerAddOnsPage({ embedded = false }) { return <CatalogWorkspace embedded={embedded} initialTab="add-ons" />; }
export function OwnerServicesAndAddOnsPage({ embedded = false }) { return <CatalogWorkspace embedded={embedded} initialTab="services" />; }
