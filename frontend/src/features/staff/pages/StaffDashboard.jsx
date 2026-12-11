import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import {
  ArrowRight,
  ClipboardList,
  LoaderCircle,
  PackageCheck,
  Plus,
  Search,
  Sparkles,
  Wrench,
  X,
} from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import Toast from '@shared/components/Toast.jsx';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import NewOrderForm from '@features/staff/components/NewOrderForm.jsx';
import { formatPeso } from '@shared/utils/formatters.js';
import { normalizePagedRows, normalizeReadyOrderLists } from '@shared/utils/orderPageData.js';
import { Card, CountUp, EmptyState, FilterChips, HeroCard, ListRow, PageHeader, PaymentBadge, PillTabs, StageBadge, StatCard } from '@shared/components/BentoUI.jsx';
import { stageDisplayLabel } from '@shared/OrderStepper/OrderStatusTracker.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import useLiveOrderStatus from '@shared/hooks/useLiveOrderStatus.js';
import { applyLiveStages } from '@shared/services/orderStatusRealtime.js';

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

const STAGE_ORDER = ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];
const STAGE_BAR_COLORS = { RECEIVED: '#94A3B8', WASHING: '#3B82F6', DRYING: '#6366F1', FOLDING: '#A855F7', READY: '#06B6D4', CLAIMED: '#22C55E' };

function orderChips(order) {
  return <><StageBadge stage={order.stage} /><PaymentBadge status={order.paymentStatus} /></>;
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
  const firstName = session?.fullName?.trim().split(/\s+/)[0] || 'there';
  const recentOrders = overview?.recentOrders || [];
  const liveStages = useLiveOrderStatus(recentOrders.map((order) => order.id), {
    enabled: recentOrders.length > 0,
    onChange: refreshDashboard,
  });
  const displayRecentOrders = applyLiveStages(recentOrders, liveStages);
  const stageCounts = overview
    ? STAGE_ORDER.map((stage) => ({ stage, label: stageDisplayLabel(stage), count: displayRecentOrders.filter((order) => order.stage === stage).length })).filter((item) => item.count > 0)
    : [];
  const recentTotal = stageCounts.reduce((sum, item) => sum + item.count, 0);

  return (
    <>
      <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />

      <PageHeader
        eyebrow="Staff workspace"
        title={`Welcome${firstName !== 'there' ? `, ${firstName}` : ''}`}
        description="Create orders, track progress, and manage the shop's pickup queue."
      />

      {overviewError && <div className="mb-5"><ErrorBox message={overviewError} onRetry={refreshDashboard} /></div>}

      <div className="bento-grid">
        <HeroCard
          eyebrow={shopStatus ? <span className="inline-flex normal-case tracking-normal"><StatusPill status={shopStatus} /></span> : null}
          title={(
            <span className="flex min-w-0 items-center gap-[14px]">
              <ShopAvatar src={shop?.profileImageUrl} name={shopName} size="xl" shape="circle" className="staff-shop-avatar" />
              <span className="min-w-0 break-words">{shopName}</span>
            </span>
          )}
          description={shopStatus === 'ACTIVE' ? 'Your shop is active. Start a new order or jump into the pickup queue.' : 'Your shop workspace is ready for daily laundry operations.'}
          action={<div className="flex flex-wrap items-center gap-2">
            <button type="button" onClick={() => setOpenPanel('new-order')} className="interactive-base inline-flex min-h-11 items-center gap-2 rounded-xl bg-white px-4 text-sm font-semibold text-brand-950 shadow-sm hover:bg-brand-50"><Plus size={17} />New order</button>
            <Link to="/staff/unclaimed" className="interactive-base inline-flex min-h-11 items-center gap-2 rounded-xl border border-white/40 px-4 text-sm font-semibold text-white hover:bg-white/10">Open queue <ArrowRight size={15} /></Link>
          </div>}
        />
        <StatCard label="Services" icon={Wrench} value={overview ? <CountUp value={overview.activeServices} format={(value) => String(Math.round(value))} fromZero /> : '\u2014'} caption="Active services" to="/staff/services" />
        <StatCard label="Add-ons" icon={Sparkles} value={overview ? <CountUp value={overview.activeAddOns} format={(value) => String(Math.round(value))} fromZero /> : '\u2014'} caption="Active add-ons" to="/staff/services?tab=add-ons" />
        <StatCard label="Orders" icon={ClipboardList} value={overview ? <CountUp value={overview.orderCount} format={(value) => String(Math.round(value))} fromZero /> : '\u2014'} caption="Shop orders" to="/staff/orders" />
        <StatCard label="Pickup Queue" icon={PackageCheck} tone="navy" value={overview ? <CountUp value={overview.awaitingPickup} format={(value) => String(Math.round(value))} fromZero /> : '\u2014'} caption="Awaiting customer pickup" to="/staff/unclaimed" />
        <Card
          title="Recent orders"
          className="bento-col-4"
          action={<Link to="/staff/orders" className="inline-flex items-center gap-1 text-xs font-semibold text-brand">View all <ArrowRight size={13} /></Link>}
        >
          {!overview ? <Loading label="Loading recent orders\u2026" /> : !displayRecentOrders.length ? (
            <EmptyState icon={ClipboardList} title="No orders yet">New shop orders will appear here.</EmptyState>
          ) : (
            <div className="divide-y divide-line/70">
              {displayRecentOrders.map((order) => (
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
        <Card title="Recent stages" className="bento-col-4" action={<span className="text-xs text-slate-500">Based on the {displayRecentOrders.length} most recent orders</span>}>
          {!overview ? <Loading label="Loading stage mix\u2026" /> : !stageCounts.length ? (
            <EmptyState icon={PackageCheck} title="No stage activity yet">Stage progress from recent orders will appear here.</EmptyState>
          ) : (
            <>
              <div className="flex h-3 w-full overflow-hidden rounded-full bg-slate-100" role="img" aria-label={stageCounts.map((item) => `${item.label}: ${item.count}`).join(', ')}>
                {stageCounts.map((item) => (
                  <span key={item.stage} style={{ width: `${(item.count / recentTotal) * 100}%`, backgroundColor: STAGE_BAR_COLORS[item.stage] }} className="h-full" />
                ))}
              </div>
              <ul className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
                {stageCounts.map((item) => (
                  <li key={item.stage} className="inline-flex items-center gap-2 text-xs font-medium text-slate-600">
                    <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: STAGE_BAR_COLORS[item.stage] }} aria-hidden="true" />
                    {item.label}<span className="font-semibold text-ink">{item.count}</span>
                  </li>
                ))}
              </ul>
            </>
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
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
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

  useEffect(() => { setSearch(''); setCategory(''); }, [tab]);

  const rows = tab === 'services' ? services : addOns;
  const categoryOf = (row) => row.category || 'Other';
  const categories = Array.from(new Set(rows.map(categoryOf)));
  const needle = search.trim().toLowerCase();
  const visibleRows = rows.filter((row) => {
    const name = (tab === 'services' ? row.name : row.itemName) || '';
    const matchesSearch = !needle || name.toLowerCase().includes(needle) || categoryOf(row).toLowerCase().includes(needle);
    return matchesSearch && (!category || categoryOf(row) === category);
  });
  const chipItems = [
    { value: '', label: 'All', count: rows.length },
    ...categories.map((name) => ({ value: name, label: name, count: rows.filter((row) => categoryOf(row) === name).length })),
  ];
  const RowIcon = tab === 'services' ? Wrench : Sparkles;

  return (
    <div className="mx-auto max-w-[980px]">
      <PageHeader eyebrow="Staff workspace" title="Services and Add-ons" description="View the active catalog your shop offers. Only the owner can change these items." />
      <Card>
        <div className="flex flex-col gap-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <PillTabs
              ariaLabel="Catalog sections"
              value={tab}
              onChange={(value) => setSearchParams(value === 'add-ons' ? { tab: 'add-ons' } : {}, { replace: true })}
              items={CATALOG_TABS.map((item) => ({ ...item, count: item.value === 'services' ? services.length : addOns.length }))}
            />
            <div className="relative min-w-0 flex-1 sm:max-w-xs">
              <Search size={16} aria-hidden="true" className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
              <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder={`Search ${tab}`} aria-label={`Search ${tab}`} className="field-input pl-10 pr-10" />
              {search && <button type="button" onClick={() => setSearch('')} aria-label="Clear search" className="interactive-base absolute right-2 top-1/2 grid h-7 w-7 -translate-y-1/2 place-items-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-ink"><X size={15} /></button>}
            </div>
          </div>
          {categories.length > 1 && <FilterChips items={chipItems} value={category} onChange={setCategory} ariaLabel="Filter by category" />}
        </div>
        <div className="mt-5">
          {error ? <ErrorBox message={error} onRetry={() => setReload((value) => value + 1)} /> : loading ? <Loading label="Loading active catalog\u2026" /> : !rows.length ? (
            <EmptyState icon={Wrench} title={tab === 'services' ? 'No active services' : 'No active add-ons'}>Ask the shop owner to add or activate {tab === 'services' ? 'services' : 'add-ons'}.</EmptyState>
          ) : !visibleRows.length ? (
            <EmptyState icon={Search} title="No matches" action={<button type="button" onClick={() => { setSearch(''); setCategory(''); }} className="btn-secondary min-h-10 px-4 text-sm">Clear filters</button>}>Try a different search or category.</EmptyState>
          ) : (
            <>
            <ul className="max-h-[65vh] divide-y divide-line/70 overflow-y-auto">
              {visibleRows.map((row) => {
                const name = tab === 'services' ? row.name : row.itemName;
                const price = tab === 'services' ? row.pricePerUnit : row.addOnPrice;
                return (
                  <li key={row.id} className="flex min-h-[74px] flex-wrap items-center gap-3 py-3.5">
                    <span className="stat-icon" aria-hidden="true"><RowIcon size={17} /></span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate font-semibold text-ink" title={name}>{name}</p>
                      <p className="mt-0.5 truncate text-xs text-slate-500" title={row.notes || categoryOf(row)}>{categoryOf(row)}{row.notes ? ` \u00b7 ${row.notes}` : ''}</p>
                    </div>
                    <span className="ml-auto text-right">
                      <span className="block text-sm font-semibold tabular-nums text-ink">{formatPeso(price)}</span>
                      <span className="block text-[10px] font-semibold uppercase tracking-wide text-slate-400">Per {row.unit || 'unit'}</span>
                    </span>
                  </li>
                );
              })}
            </ul>
            <p className="mt-3 text-xs text-slate-400">{visibleRows.length} total</p>
            </>
          )}
        </div>
      </Card>
    </div>
  );
}
