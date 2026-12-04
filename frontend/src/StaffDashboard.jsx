import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import {
  ArrowRight,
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
import NewOrderForm from './NewOrderForm.jsx';
import { formatPeso } from './formatters.js';
import { normalizePagedRows, normalizeReadyOrderLists } from './orderPageData.js';
import { Card, EmptyState, HeroCard, ListRow, PageHeader, PillTabs, StatCard, StatusChip } from './components/BentoUI.jsx';
import { stageDisplayLabel } from './components/OrderStatusTracker.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';

function StatusPill({ status }) {
  const kind =
    status === 'ACTIVE' ? 'badge-success' :
    status === 'PENDING' ? 'badge-warning' :
    'badge-danger';
  const label = (status || 'UNKNOWN').replaceAll('_', ' ')
    .toLowerCase().replace(/\b\w/g, (l) => l.toUpperCase());
  return <span className={`badge ${kind}`}>{label}</span>;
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
        <button type="button" onClick={onRetry} className="ml-3 font-semibold underline underline-offset-2 hover:text-rose-900">
          Try again
        </button>
      )}
    </div>
  );
}

function useFocusTrap(ref, active) {
  useEffect(() => {
    if (!active || !ref.current) return;
    const focusable = ref.current.querySelectorAll(
      'a[href],button:not([disabled]),textarea,input,select,[tabindex]:not([tabindex="-1"])'
    );
    if (!focusable.length) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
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

export function FloatingPanel({ id, title, description, onClose, children }) {
  const panelRef = useRef(null);
  useFocusTrap(panelRef, true);

  useEffect(() => {
    const handleKey = (e) => { if (e.key === 'Escape') onClose(); };
    document.addEventListener('keydown', handleKey);
    return () => document.removeEventListener('keydown', handleKey);
  }, [onClose]);

  return (
    <div
      className="modal-backdrop fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-4 sm:items-center"
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={`${id}-title`}
        className={`modal-panel flex max-h-[90vh] w-full flex-col rounded-3xl bg-white shadow-2xl ${id === 'new-order' ? 'max-w-[980px]' : 'max-w-2xl'}`}
      >
        <div className="flex shrink-0 items-center justify-between border-b border-line px-6 py-4">
          <div><h2 id={`${id}-title`} className="text-lg font-semibold text-ink">{title}</h2>{description && <p className="mt-1 text-xs text-slate-500">{description}</p>}</div>
          <button type="button" onClick={onClose} aria-label="Close panel" className="btn-ghost h-9 w-9 rounded-xl text-slate-500">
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

function orderChips(order) {
  const stageTone = order.stage === 'CLAIMED' ? 'success' : order.stage === 'READY' ? 'info' : 'brand';
  const paymentTone = order.paymentStatus === 'PAID' ? 'success' : order.paymentStatus === 'PENDING' ? 'info' : 'warning';
  const paymentText = order.paymentStatus === 'PAID' ? 'Paid' : order.paymentStatus === 'PENDING' ? 'Pending online' : 'Unpaid';
  return <><StatusChip tone={stageTone}>{stageDisplayLabel(order.stage)}</StatusChip><StatusChip tone={paymentTone}>{paymentText}</StatusChip></>;
}

export default function StaffDashboard({ initialPanel: initialPanelProp }) {
  const { session } = useAuth();
  const location = useLocation();
  const initialPanel = initialPanelProp ?? location.state?.openPanel ?? null;
  const [openPanel, setOpenPanel] = useState(initialPanel);
  useEffect(() => {
    if (initialPanelProp !== undefined) setOpenPanel(initialPanelProp);
  }, [initialPanelProp]);
  const [newOrderDirty, setNewOrderDirty] = useState(false);
  const [discardDialog, setDiscardDialog] = useState(false);
  const [toast, setToast] = useState(
    location.state?.toast ? { type: 'success', message: location.state.toast } : null
  );
  const [overview, setOverview] = useState(null);
  const [overviewError, setOverviewError] = useState('');
  const [reload, setReload] = useState(0);

  const refreshDashboard = () => setReload((value) => value + 1);
  const requestClose = () => {
    if (discardDialog) return;
    if (openPanel === 'new-order' && newOrderDirty) { setDiscardDialog(true); return; }
    setOpenPanel(null);
    setNewOrderDirty(false);
  };
  const discardNewOrder = () => { setDiscardDialog(false); setOpenPanel(null); setNewOrderDirty(false); };

  useEffect(() => {
    let active = true;
    setOverviewError('');
    Promise.allSettled([
      api.get('/api/shops/services'),
      api.get('/api/shops/add-ons'),
      api.get('/api/shops/orders', { params: { page: 0 } }),
      api.get('/api/shops/mine/ready-orders'),
    ]).then(([serviceResult, addOnResult, orderResult, readyResult]) => {
      if (!active) return;
      const services = serviceResult.status === 'fulfilled' && Array.isArray(serviceResult.value?.data) ? serviceResult.value.data : [];
      const addOns = addOnResult.status === 'fulfilled' && Array.isArray(addOnResult.value?.data) ? addOnResult.value.data : [];
      const orders = orderResult.status === 'fulfilled' ? normalizePagedRows(orderResult.value?.data) : null;
      const ready = readyResult.status === 'fulfilled' ? normalizeReadyOrderLists(readyResult.value?.data) : null;
      if (!orders || !ready) setOverviewError('Some dashboard details could not be loaded. Refresh to try again.');
      setOverview({
        activeServices: services.filter((item) => item.active).length,
        activeAddOns: addOns.filter((item) => item.active).length,
        orderCount: orders?.totalElements || 0,
        recentOrders: (orders?.content || []).slice(0, 5),
        awaitingPickup: ready?.unclaimed?.length || 0,
      });
    });
    return () => { active = false; };
  }, [reload]);

  const shop = session?.shop;
  const shopName = shop?.name || 'Your shop';
  const shopStatus = shop?.status || session?.shopStatus;
  const initials = shopName.trim().split(/\s+/).slice(0, 2).map((word) => word[0].toUpperCase()).join('');
  const firstName = session?.fullName?.trim().split(/\s+/)[0] || 'there';

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      <PageHeader
        eyebrow="Staff workspace"
        title={`Welcome${firstName !== 'there' ? `, ${firstName}` : ''}`}
        description="Create orders, track progress, and manage the shop's pickup queue."
      />

      {overviewError && <div className="mb-5"><ErrorBox message={overviewError} onRetry={refreshDashboard} /></div>}

      <HeroCard
        eyebrow="Shop"
        className="mb-5"
        title={shopName}
        description={shopStatus === 'ACTIVE' ? 'Your shop is active. Start a new order or jump into the queue.' : 'Your shop workspace is ready for daily laundry operations.'}
        action={<button type="button" onClick={() => setOpenPanel('new-order')} className="btn-accent min-h-12 px-5 text-base"><Plus size={19} />New order</button>}
      >
        <div className="mt-6 flex flex-wrap items-center gap-3">
          <span className="grid h-14 w-14 place-items-center rounded-2xl bg-white/10 text-lg font-bold ring-1 ring-white/20">{initials || <Store size={24} />}</span>
          {shopStatus && <StatusPill status={shopStatus} />}
        </div>
      </HeroCard>

      <div className="bento-grid">
        <StatCard label="Services" value={overview ? overview.activeServices : '\u2014'} caption="Active services" to="/staff/services" />
        <StatCard label="Add-ons" value={overview ? overview.activeAddOns : '\u2014'} caption="Active add-ons" to="/staff/services?tab=add-ons" />
        <StatCard label="Orders" value={overview ? overview.orderCount : '\u2014'} caption="Shop orders" to="/staff/orders" />
        <StatCard label="Pickup Queue" value={overview ? overview.awaitingPickup : '\u2014'} caption="Awaiting customer pickup" to="/staff/unclaimed" />
        <Card
          title="Recent orders"
          className="bento-col-4"
          action={<Link to="/staff/orders" className="inline-flex items-center gap-1 text-xs font-semibold text-brand">View all <ArrowRight size={13} /></Link>}
        >
          {!overview ? <Loading label="Loading recent orders\u2026" /> : !overview.recentOrders.length ? (
            <EmptyState icon={ClipboardList} title="No orders yet">New shop orders will appear here.</EmptyState>
          ) : (
            <div className="divide-y divide-line/70">
              {overview.recentOrders.map((order) => (
                <ListRow
                  key={order.id}
                  to={`/staff/orders/${encodeURIComponent(order.id)}`}
                  primary={`${order.orderCode} \u00b7 ${order.customerName || 'Customer'}`}
                  secondary={`${order.serviceName || 'Laundry service'} \u00b7 ${order.createdAt ? new Date(order.createdAt).toLocaleString() : ''}`}
                  meta={<OrderQuantityBadge order={order} />}
                  status={orderChips(order)}
                  amount={formatPeso(order.totalPrice)}
                />
              ))}
            </div>
          )}
        </Card>
      </div>

      {openPanel === 'new-order' && (
        <FloatingPanel id="new-order" title="New order" description="Choose an active service and quantity; the server computes the amount from current catalog prices." onClose={requestClose}>
          <NewOrderForm onDirtyChange={setNewOrderDirty} onCreated={refreshDashboard} />
        </FloatingPanel>
      )}
      {discardDialog && <ConfirmDialog title="Discard this order?" message="The information entered for this order will be lost." confirmLabel="Discard" cancelLabel="Keep editing" tone="danger" initialFocus="cancel" onConfirm={discardNewOrder} onCancel={() => setDiscardDialog(false)} />}
    </>
  );
}

const CATALOG_TABS = [
  { value: 'services', label: 'Services' },
  { value: 'add-ons', label: 'Add-ons' },
];

export function StaffCatalogPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = searchParams.get('tab') === 'add-ons' ? 'add-ons' : 'services';
  const [services, setServices] = useState([]);
  const [addOns, setAddOns] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true); setError('');
    Promise.all([api.get('/api/shops/services'), api.get('/api/shops/add-ons')])
      .then(([serviceResult, addOnResult]) => {
        if (!active) return;
        setServices(Array.isArray(serviceResult.data) ? serviceResult.data.filter((item) => item.active) : []);
        setAddOns(Array.isArray(addOnResult.data) ? addOnResult.data.filter((item) => item.active) : []);
      })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason, 'The catalog could not be loaded.')); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [reload]);

  const rows = tab === 'services' ? services : addOns;

  return (
    <>
      <PageHeader eyebrow="Staff workspace" title="Services and Add-ons" description="View the active catalog your shop offers. Only the owner can change these items." />
      <Card>
        <PillTabs
          ariaLabel="Catalog sections"
          value={tab}
          onChange={(value) => setSearchParams(value === 'add-ons' ? { tab: 'add-ons' } : {}, { replace: true })}
          items={CATALOG_TABS.map((item) => ({ ...item, count: item.value === 'services' ? services.length : addOns.length }))}
        />
        <div className="mt-5">
          {error ? <ErrorBox message={error} onRetry={() => setReload((value) => value + 1)} /> : loading ? <Loading label="Loading active catalog\u2026" /> : !rows.length ? (
            <EmptyState icon={Wrench} title={tab === 'services' ? 'No active services' : 'No active add-ons'}>Ask the shop owner to add or activate {tab === 'services' ? 'services' : 'add-ons'}.</EmptyState>
          ) : (
            <ul className="divide-y divide-line/70">
              {rows.map((row) => {
                const name = tab === 'services' ? row.name : row.itemName;
                const price = tab === 'services' ? row.pricePerUnit : row.addOnPrice;
                return (
                  <li key={row.id} className="flex flex-wrap items-center justify-between gap-3 py-4">
                    <div className="min-w-0">
                      <p className="font-semibold text-ink">{name}</p>
                      <p className="mt-0.5 text-xs text-slate-500">{row.category || 'Other'}{row.notes ? ` \u00b7 ${row.notes}` : ''}</p>
                    </div>
                    <span className="text-sm font-semibold text-ink">{formatPeso(price)} <span className="font-normal text-slate-500">per {row.unit || 'unit'}</span></span>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      </Card>
    </>
  );
}
