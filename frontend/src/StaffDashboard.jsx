/**
 * StaffDashboard — /staff route for STAFF role.
 * Uses shared interaction classes from index.css throughout.
 */

import { useEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import {
  ArrowRight,
  CircleHelp,
  ClipboardList,
  LoaderCircle,
  Plus,
  Store,
  Wrench,
  X,
} from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { useAuth } from './AuthContext.jsx';
import Toast from './Toast.jsx';
import ConfirmDialog from './ConfirmDialog.jsx';
import { isTopModal, registerModal } from './modalStack.js';
import { OrdersListPage } from './OrdersPages.jsx';
import { OwnerUnclaimedPage } from './OwnerOperationsPages.jsx';
import NewOrderForm from './NewOrderForm.jsx';
import { formatPeso } from './formatters.js';

// ── Helpers ──────────────────────────────────────────────────────────────────

function StatusPill({ status }) {
  const kind =
    status === 'ACTIVE' ? 'bg-emerald-50 text-emerald-800 ring-emerald-200' :
    status === 'PENDING' ? 'bg-amber-50 text-amber-800 ring-amber-200' :
    'bg-rose-50 text-rose-800 ring-rose-200';
  const label = (status || 'UNKNOWN').replaceAll('_', ' ')
    .toLowerCase().replace(/\b\w/g, (l) => l.toUpperCase());
  return (
    <span className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset ${kind}`}>
      {label}
    </span>
  );
}

function Loading({ label = 'Loading\u2026' }) {
  return (
    <div role="status" className="flex min-h-32 items-center justify-center gap-3 text-sm text-slate-500">
      <LoaderCircle size={18} className="animate-spin text-brand" />
      {label}
    </div>
  );
}

function ErrorBox({ message, onRetry }) {
  if (!message) return null;
  return (
    <div role="alert" className="rounded-2xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
      {message}
      {onRetry && (
        <button type="button" onClick={onRetry}
          className="interactive-base ml-3 font-semibold underline underline-offset-2 hover:text-rose-900">
          Try again
        </button>
      )}
    </div>
  );
}

// ── Focus trap ───────────────────────────────────────────────────────────────

function useFocusTrap(ref, active) {
  useEffect(() => {
    if (!active || !ref.current) return;
    const focusable = ref.current.querySelectorAll(
      'a[href],button:not([disabled]),textarea,input,select,[tabindex]:not([tabindex="-1"])'
    );
    if (!focusable.length) return;
    const first = focusable[0];
    const last  = focusable[focusable.length - 1];
    first.focus();
    const trap = (e) => {
      if (e.key !== 'Tab') return;
      if (e.shiftKey) {
        if (document.activeElement === first) { e.preventDefault(); last.focus(); }
      } else {
        if (document.activeElement === last) { e.preventDefault(); first.focus(); }
      }
    };
    document.addEventListener('keydown', trap);
    return () => document.removeEventListener('keydown', trap);
  }, [ref, active]);
}

// ── Floating panel modal ─────────────────────────────────────────────────────

export function FloatingPanel({ id, title, description, onClose, children }) {
  const panelRef = useRef(null);
  const modalId = `staff-panel-${id}`;
  useFocusTrap(panelRef, true);

  useEffect(() => {
    const unregister = registerModal(modalId);
    const handleKey = (e) => { if (e.key === 'Escape' && isTopModal(modalId)) onClose(); };
    document.addEventListener('keydown', handleKey);
    return () => { document.removeEventListener('keydown', handleKey); unregister(); };
  }, [onClose, modalId]);

  return (
    <div
      className="modal-backdrop fixed inset-0 z-modal flex items-end justify-center bg-slate-950/45 p-4 sm:items-center"
      onClick={(e) => { if (e.target === e.currentTarget && isTopModal(modalId)) onClose(); }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={`${id}-title`}
        className={`modal-panel flex max-h-[90vh] w-full flex-col rounded-3xl bg-white shadow-2xl ${id === 'orders' || id === 'pickup' ? 'max-w-[1200px]' : id === 'new-order' ? 'max-w-[860px]' : 'max-w-2xl'}`}
      >
        <div className="flex shrink-0 items-center justify-between border-b border-slate-100 px-6 py-4">
          <div><h2 id={`${id}-title`} className="text-lg font-semibold text-ink">{title}</h2>{description && <p className="mt-1 text-xs text-slate-500">{description}</p>}</div>
          {/* Close uses btn-ghost for consistent icon-button feedback */}
          <button type="button" onClick={onClose} aria-label="Close panel"
            className="btn-ghost h-9 w-9 rounded-xl text-slate-500">
            <X size={18} />
          </button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-4 py-5 sm:px-6">
          {children}
        </div>
      </div>
    </div>
  );
}

// ── Panel content: Services ──────────────────────────────────────────────────

function ServicesPanel() {
  const [services, setServices] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError]     = useState('');
  const [reload, setReload]   = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    api.get('/api/shops/services')
      .then(({ data }) => { if (active) setServices(Array.isArray(data) ? data : []); })
      .catch((r) => { if (active) setError(apiErrorMessage(r)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  if (loading) return <Loading label="Loading services\u2026" />;
  if (error)   return <ErrorBox message={error} onRetry={() => { setLoading(true); setReload((n) => n + 1); }} />;
  if (!services?.length) return (
    <p className="rounded-2xl border border-dashed border-slate-200 bg-slate-50 px-6 py-10 text-center text-sm text-slate-500">
      No active services. Ask the shop owner to activate services.
    </p>
  );
  return (
    <ul className="divide-y divide-slate-100">
      {services.map((s) => (
        <li key={s.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
          <div>
            <p className="font-semibold text-ink">{s.name}</p>
            <p className="mt-0.5 text-xs text-slate-500">
              {s.category || 'Other'}
              {s.billingType ? ` \u00b7 ${s.billingType.replaceAll('_', ' ')}` : ''}
              {s.capacityKg  ? ` \u00b7 up to ${s.capacityKg} kg/load` : ''}
              {s.minimumKg   ? ` \u00b7 min ${s.minimumKg} kg` : ''}
            </p>
            {s.notes && <p className="mt-1 text-xs text-slate-500">{s.notes}</p>}
          </div>
          <span className="text-sm font-semibold text-teal-700">
            {formatPeso(s.pricePerUnit)} per {s.unit || 'unit'}
          </span>
        </li>
      ))}
    </ul>
  );
}

// ── Panel content: Add-ons ───────────────────────────────────────────────────

function AddOnsPanel() {
  const [addOns, setAddOns] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError]     = useState('');
  const [reload, setReload]   = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    api.get('/api/shops/add-ons')
      .then(({ data }) => { if (active) setAddOns(Array.isArray(data) ? data.filter((a) => a.active) : []); })
      .catch((r) => { if (active) setError(apiErrorMessage(r)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  if (loading) return <Loading label="Loading add-ons\u2026" />;
  if (error)   return <ErrorBox message={error} onRetry={() => { setLoading(true); setReload((n) => n + 1); }} />;
  if (!addOns?.length) return (
    <p className="rounded-2xl border border-dashed border-slate-200 bg-slate-50 px-6 py-10 text-center text-sm text-slate-500">
      No active add-ons. Ask the shop owner to activate add-ons.
    </p>
  );
  return (
    <ul className="divide-y divide-slate-100">
      {addOns.map((a) => (
        <li key={a.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
          <div>
            <p className="font-semibold text-ink">{a.itemName}</p>
            <p className="mt-0.5 text-xs text-slate-500">{a.category}</p>
            {a.trackStock && <p className="mt-0.5 text-xs text-slate-400">Stock: {a.stockOnHand ?? 'N/A'}</p>}
          </div>
          <span className="text-sm font-semibold text-teal-700">
            {formatPeso(a.addOnPrice)} per {a.unit || 'unit'}
          </span>
        </li>
      ))}
    </ul>
  );
}

// ── Tiles ────────────────────────────────────────────────────────────────────

const TILES = [
  { id: 'services', label: 'Services',      icon: Wrench,       description: 'Active catalog',           summaryKey: 'services' },
  { id: 'addons',   label: 'Add-ons',        icon: Plus,         description: 'Detergents & extras',      summaryKey: 'addons'   },
  { id: 'orders',   label: 'Orders',         icon: ClipboardList,description: 'Shop order records',       summaryKey: null       },
  { id: 'pickup',   label: 'Pickup Queue',   icon: CircleHelp,   description: 'Awaiting customer pickup', summaryKey: null       },
];

// ── Shop header ──────────────────────────────────────────────────────────────

function ShopHeader({ session }) {
  const shop    = session?.shop;
  const name    = shop?.name || 'Your Shop';
  const status  = shop?.status || session?.shopStatus;
  const initials = name.trim().split(/\s+/).slice(0, 2).map((w) => w[0].toUpperCase()).join('');
  const imageUrl = shop?.profileImage || shop?.logoUrl || shop?.logo || null;

  return (
    <div className="mb-7 flex flex-wrap items-center gap-4 rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-6">
      <div className="shrink-0">
        {imageUrl
          ? <img src={imageUrl} alt={name} className="h-16 w-16 rounded-2xl object-cover ring-2 ring-slate-100" />
          : <div aria-hidden="true"
               className="grid h-16 w-16 place-items-center rounded-2xl bg-teal-50 text-2xl font-bold text-brand ring-2 ring-teal-100">
              {initials || <Store size={28} />}
            </div>
        }
      </div>
      <div className="min-w-0 flex-1">
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-slate-400">Shop</p>
        <h1 className="mt-0.5 truncate text-xl font-semibold text-ink">{name}</h1>
        {status && <div className="mt-1.5"><StatusPill status={status} /></div>}
      </div>
      {/* btn-primary provides lift + darken + press + focus ring */}
    </div>
  );
}

// ── Main ─────────────────────────────────────────────────────────────────────

export default function StaffDashboard() {
  const { session }  = useAuth();
  const location     = useLocation();
  const initialPanel = location.state?.openPanel ?? null;
  const [openPanel, setOpenPanel] = useState(initialPanel);
  const [newOrderDirty, setNewOrderDirty] = useState(false);
  const [discardDialog, setDiscardDialog] = useState(false);
  const [toast, setToast] = useState(
    location.state?.toast ? { type: 'success', message: location.state.toast } : null
  );

  // Tile badge counts
  const [counts, setCounts] = useState({ services: null, addons: null });
  const [countsReload, setCountsReload] = useState(0);
  const refreshDashboard = () => setCountsReload((value) => value + 1);
  const requestClose = () => {
    if (discardDialog) return;
    if (openPanel === 'new-order' && newOrderDirty) { setDiscardDialog(true); return; }
    setOpenPanel(null);
    setNewOrderDirty(false);
  };
  const discardNewOrder = () => { setDiscardDialog(false); setOpenPanel(null); setNewOrderDirty(false); };
  useEffect(() => {
    let active = true;
    Promise.allSettled([api.get('/api/shops/services'), api.get('/api/shops/add-ons')])
      .then(([svc, addon]) => {
        if (!active) return;
        setCounts({
          services: svc.status === 'fulfilled' && Array.isArray(svc.value?.data)
            ? svc.value.data.filter((s) => s.active).length : null,
          addons: addon.status === 'fulfilled' && Array.isArray(addon.value?.data)
            ? addon.value.data.filter((a) => a.active).length : null,
        });
      });
    return () => { active = false; };
  }, [countsReload]);

  const firstName  = session?.fullName?.trim().split(/\s+/)[0] || 'there';
  const activeTile = TILES.find((t) => t.id === openPanel);

  const panelTitle = { services: 'Services', addons: 'Add-ons', orders: 'Orders', pickup: 'Pickup Queue' }[openPanel] || '';

  const renderBody = () => {
    if (openPanel === 'services') return <ServicesPanel />;
    if (openPanel === 'addons')   return <AddOnsPanel />;
    if (openPanel === 'orders')   return <OrdersListPage embedded />;
    if (openPanel === 'pickup')   return <OwnerUnclaimedPage staff embedded />;
    if (openPanel === 'new-order') return <NewOrderForm onDirtyChange={setNewOrderDirty} onCreated={refreshDashboard} />;
    return null;
  };

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      <ShopHeader session={session} />

      <div className="mb-6">
        <p className="text-xs font-bold uppercase tracking-[0.16em] text-brand">Staff workspace</p>
        <h2 className="mt-1 text-2xl font-semibold text-ink">
          Welcome{firstName !== 'there' ? `, ${firstName}` : ''}
        </h2>
        <p className="mt-1 text-sm text-slate-500">
          Create orders, track progress, and manage the shop's pickup queue.
        </p>
      </div>

      <div className="mb-7">
        <button type="button" onClick={() => setOpenPanel('new-order')} className="btn-primary min-h-11 text-sm px-4">
          <Plus size={16} /> New order
        </button>
      </div>

      {/* Tile grid — .tile-card handles all hover/active/focus feedback */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4" role="list" aria-label="Staff workspace actions">
        {TILES.map(({ id, label, icon: Icon, description, summaryKey }) => {
          const count   = summaryKey !== null ? counts[summaryKey] : null;
          const summary = count !== null ? `${count} active` : description;
          return (
            <button key={id} type="button" role="listitem"
              onClick={() => setOpenPanel(id)}
              className="tile-card flex flex-col items-start gap-3 text-left"
              aria-haspopup="dialog">
              <span className="grid h-11 w-11 place-items-center rounded-xl bg-teal-50 text-brand">
                <Icon size={21} aria-hidden="true" />
              </span>
              <div>
                <p className="text-base font-semibold text-ink">{label}</p>
                <p className="mt-0.5 text-xs text-slate-500">{summary}</p>
              </div>
              <span className="mt-auto inline-flex items-center gap-1 text-xs font-semibold text-brand">
                Open <ArrowRight size={12} />
              </span>
            </button>
          );
        })}
      </div>

      {openPanel && (activeTile || openPanel === 'new-order') && (
        <FloatingPanel id={openPanel} title={panelTitle} description={openPanel === 'orders' ? 'Create and track orders for your shop.' : openPanel === 'pickup' ? 'Finished orders awaiting customer pickup.' : undefined} onClose={requestClose}>
          {renderBody()}
        </FloatingPanel>
      )}
      {discardDialog && <ConfirmDialog title="Discard this order?" message="The information entered for this order will be lost." confirmLabel="Discard" cancelLabel="Keep editing" tone="danger" initialFocus="cancel" onConfirm={discardNewOrder} onCancel={() => setDiscardDialog(false)} />}
    </>
  );
}
