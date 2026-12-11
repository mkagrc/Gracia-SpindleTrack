import { useEffect, useState } from 'react';
import { CircleHelp, ClipboardList, LoaderCircle, Plus, RefreshCw, Wrench } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { formatPeso } from '@shared/utils/formatters.js';
import { capacityLabel, minimumLabel } from '@shared/utils/orderPricing.js';
import { OwnerUnclaimedPage } from '@shared/components/UnclaimedOrdersPage.jsx';
import { OrdersListPage } from '@shared/components/OrdersPages.jsx';

const money = formatPeso;

function Loading({ label = 'Loading\u2026' }) {
  return <div role="status" className="flex min-h-40 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />{label}</div>;
}
function ErrorBox({ message, onRetry }) {
  if (!message) return null;
  return <div role="alert" className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800"><span>{message}</span>{onRetry && <button type="button" onClick={onRetry} className="min-h-9 rounded-lg px-3 font-semibold hover:bg-rose-100">Try again</button>}</div>;
}
function Empty({ icon: Icon = Wrench, title, children }) {
  return <div className="rounded-2xl border border-dashed border-slate-200 bg-white px-6 py-10 text-center"><Icon size={23} className="mx-auto text-brand" /><h3 className="mt-3 font-semibold text-ink">{title}</h3>{children && <p className="mx-auto mt-2 max-w-lg text-sm leading-6 text-slate-500">{children}</p>}</div>;
}

export function LegacyStaffServicesPanel() {
  const [services, setServices] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  useEffect(() => {
    let active = true;
    api.get('/api/shops/services').then(({ data }) => { if (active) setServices(Array.isArray(data) ? data : []); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);
  return <section className="mt-6 rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6"><div className="mb-4 flex items-center justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Read only</p><h2 className="mt-1 text-lg font-semibold">Active shop services</h2></div><button type="button" disabled={loading} onClick={() => { setLoading(true); setReload((value) => value + 1); }} className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-slate-200 px-3 text-xs font-semibold text-slate-700 disabled:opacity-50"><RefreshCw size={14} />Refresh</button></div>{error && <ErrorBox message={error} onRetry={() => { setLoading(true); setReload((value) => value + 1); }} />}{loading ? <Loading label={'Loading active services\u2026'} /> : !services?.length ? <Empty title="No active services">Ask the shop owner to add or activate services.</Empty> : <ul className="divide-y divide-slate-100">{services.map((service) => <li key={service.id} className="flex items-center justify-between gap-3 py-3"><span className="font-medium text-ink">{service.name}</span><span className="text-sm text-slate-600">{money(service.pricePerUnit)} per {service.unit}</span></li>)}</ul>}</section>;
}

export function StaffServicesPanel() {
  const [services, setServices] = useState(null); const [addOns, setAddOns] = useState(null);
  const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  const [openSection, setOpenSection] = useState(null);
  useEffect(() => { let active = true; Promise.all([api.get('/api/shops/services'), api.get('/api/shops/add-ons')]).then(([serviceResult, addOnResult]) => { if (active) { setServices(Array.isArray(serviceResult.data) ? serviceResult.data : []); setAddOns(Array.isArray(addOnResult.data) ? addOnResult.data : []); } }).catch((reason) => { if (active) setError(apiErrorMessage(reason)); }).finally(() => { if (active) setLoading(false); }); return () => { active = false; }; }, [reload]);
  const refresh = () => { setLoading(true); setReload((value) => value + 1); };
  const cards = [
    { id: 'services', title: 'Services', summary: loading ? 'Loading…' : `${services?.length || 0} active service${services?.length === 1 ? '' : 's'}`, icon: Wrench },
    { id: 'add-ons', title: 'Add-ons', summary: loading ? 'Loading…' : `${addOns?.length || 0} active add-on${addOns?.length === 1 ? '' : 's'}`, icon: Plus },
    { id: 'orders', title: 'Orders', summary: 'View shop order records', icon: ClipboardList },
    { id: 'pickup', title: 'Pickup Queue', summary: 'Finished orders awaiting pickup', icon: CircleHelp },
  ];
  const renderCatalog = (kind) => {
    if (loading) return <Loading label="Loading active catalog…" />;
    if (error) return <ErrorBox message={error} onRetry={refresh} />;
    if (kind === 'services') return !services?.length ? <Empty title="No active services">Ask the shop owner to add or activate services.</Empty> : <ul className="divide-y divide-slate-100">{services.map((service) => <li key={service.id} className="py-3"><div className="flex flex-wrap justify-between gap-2"><span className="font-medium text-ink">{service.name}</span><span className="text-sm text-slate-600">{money(service.pricePerUnit)} per {service.unit}{service.capacityKg ? ` · ${capacityLabel(service.capacityKg)}` : ''}{service.minimumKg ? ` · ${minimumLabel(service.minimumKg)}` : ''}</span></div><p className="mt-1 text-xs text-slate-500">{`${service.category || 'Other'} · ${String(service.billingType || service.unit).replaceAll('_', ' ')}`}</p>{service.notes && <p className="mt-1 text-xs text-slate-500">{service.notes}</p>}</li>)}</ul>;
    return !addOns?.length ? <Empty title="No active add-ons">Ask the shop owner to add or activate add-ons.</Empty> : <ul className="divide-y divide-slate-100">{addOns.map((item) => <li key={item.id} className="py-3"><div className="flex flex-wrap justify-between gap-2"><span className="font-medium text-ink">{item.itemName}</span><span className="text-sm text-slate-600">{money(item.addOnPrice)} per {item.unit}</span></div><p className="mt-1 text-xs text-slate-500">{item.category}</p></li>)}</ul>;
  };
  return <section className="mt-6 space-y-4"><div className="flex items-end justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Staff workspace</p><h2 className="mt-1 text-lg font-semibold">Shop workspace</h2><p className="mt-1 text-sm text-slate-500">Open one section at a time to keep the dashboard focused.</p></div><button type="button" disabled={loading} onClick={refresh} className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-slate-200 px-3 text-xs font-semibold disabled:opacity-50"><RefreshCw size={14} />Refresh</button></div>{error && <ErrorBox message={error} onRetry={refresh} />}<div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">{cards.map(({ id, title, summary, icon: Icon }) => <button key={id} type="button" onClick={() => setOpenSection((current) => current === id ? null : id)} className={`rounded-2xl border p-4 text-left transition ${openSection === id ? 'border-brand-300 bg-brand-50 shadow-sm' : 'border-slate-100 bg-white shadow-soft hover:border-brand-200 hover:bg-brand-50/50'}`} aria-expanded={openSection === id}><span className={`grid h-10 w-10 place-items-center rounded-xl ${openSection === id ? 'bg-white text-brand' : 'bg-brand-50 text-brand'}`}><Icon size={19} /></span><span className="mt-3 block text-sm font-semibold text-ink">{title}</span><span className="mt-1 block text-xs text-slate-500">{summary}</span></button>)}</div>{openSection && <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6"><div className="mb-4 flex items-center justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">{cards.find((card) => card.id === openSection)?.title}</p><h3 className="mt-1 text-lg font-semibold">{openSection === 'orders' ? 'Shop orders' : openSection === 'pickup' ? 'Pickup Queue' : 'Active shop catalog'}</h3></div><button type="button" onClick={() => setOpenSection(null)} className="text-xs font-semibold text-slate-500">Close</button></div>{openSection === 'orders' ? <OrdersListPage /> : openSection === 'pickup' ? <OwnerUnclaimedPage staff /> : renderCatalog(openSection)}</section>}</section>;
}
export default StaffServicesPanel;
