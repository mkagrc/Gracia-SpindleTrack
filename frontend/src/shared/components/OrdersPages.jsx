import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, BadgeCheck, Check, ClipboardList, Copy, ExternalLink, LoaderCircle, Pencil, Plus, RefreshCw, Search, Trash2, X } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import ConfirmDialog from '@shared/components/ConfirmDialog.jsx';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';
import Toast from '@shared/components/Toast.jsx';
import DeleteOrderDialog from '@features/staff/components/DeleteOrderDialog.jsx';
import EditOrderForm from '@features/staff/components/EditOrderForm.jsx';
import { orderActionAvailability } from '@shared/utils/orderActions.js';
import { stageDisplayLabel } from '@shared/OrderStepper/OrderStatusTracker.jsx';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import { normalizeOrderDetailResponse, normalizePagedRows } from '@shared/utils/orderPageData.js';
import { formatDateTime, formatPeso } from '@shared/utils/formatters.js';
import usePaymentSync from '@features/payment/services/usePaymentSync.js';
import { QRCodeSVG } from 'qrcode.react';
import InvoiceSection from '@shared/components/InvoiceSection.jsx';
import { formatOrderQuantity, quantityInputRules, previewOrderTotal } from '@shared/utils/orderPricing.js';
import { BillingTag, Card, EmptyState, FilterChips, ListRow, PageHeader, PaymentBadge, StageBadge } from '@shared/components/BentoUI.jsx';
import OrderSummaryCard from '@shared/components/OrderSummaryCard.jsx';
import useLiveOrderStatus from '@shared/hooks/useLiveOrderStatus.js';
import { applyLiveStages, liveStageOrApi } from '@shared/services/orderStatusRealtime.js';

export const LAUNDRY_STAGES = ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];
export const nextLaundryStage = (stage) => { const index = LAUNDRY_STAGES.indexOf(stage); return index >= 0 && index < LAUNDRY_STAGES.length - 1 ? LAUNDRY_STAGES[index + 1] : null; };
const money = formatPeso;
const stageName = stageDisplayLabel;
const dateTime = formatDateTime;
export function createClientRequestId(cryptoSource = globalThis.crypto) {
  if (cryptoSource?.randomUUID) return cryptoSource.randomUUID();
  if (!cryptoSource?.getRandomValues) throw new Error('Secure UUID generation is unavailable.');
  const bytes = cryptoSource.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
export const paymentStatusLabel = (status) => status === 'PAID' ? 'Paid' : status === 'PENDING' ? 'Pending online' : 'Unpaid';
export const suggestTotalPrice = (pricePerUnit, kilos) => { const estimate = previewOrderTotal({ billingType: 'PER_KG', pricePerUnit }, kilos); return estimate.total > 0 || Number(pricePerUnit) === 0 ? estimate.total.toFixed(2) : ''; };
export const quantityInputLabel = (service) => quantityInputRules(typeof service === 'string' ? { unit: service } : service || {}).label;
export const orderQuantityDisplay = (order) => formatOrderQuantity(order);
export const weightLabel = () => 'Quantity';
export const createOrderPayload = (fields, linkedEmail = '') => { const { kilos, totalPrice, price, pricePerUnit, unit, ...rest } = fields; return { ...rest, quantity: fields.quantity ?? kilos, ...(linkedEmail.trim() ? { customerEmail: linkedEmail.trim() } : {}) }; };
export function customerOrderSnapshot(rows, total) {
  const pageRows = Array.isArray(rows) ? rows : [];
  const parsedTotal = Number(total);
  return {
    totalOrders: Number.isFinite(parsedTotal) && parsedTotal >= 0 ? parsedTotal : pageRows.length,
    ordersOnPage: pageRows.length,
    inProgressOnPage: pageRows.filter((order) => order?.stage && order.stage !== 'CLAIMED').length,
    readyOnPage: pageRows.filter((order) => order?.stage === 'READY').length,
  };
}
export function stageProgressPercent(stage) {
  const index = LAUNDRY_STAGES.indexOf(stage);
  return index < 0 ? 0 : Math.round((index / (LAUNDRY_STAGES.length - 1)) * 100);
}
function Loading({ label = 'Loading orders\u2026' }) { return <div role="status" className="flex min-h-56 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />{label}</div>; }
function ErrorMessage({ error, retry }) { return error ? <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">{error}{retry && <button type="button" onClick={retry} className="font-semibold underline">Try again</button>}</div> : null; }
function StagePill({ stage }) { return <StageBadge stage={stage} />; }
function PaymentPill({ status }) { return <PaymentBadge status={status} />; }

export function OrdersListPage({ readOnly = false }) {
  const [stage, setStage] = useState(''); const [search, setSearch] = useState('');
  const [rows, setRows] = useState([]); const [total, setTotal] = useState(0);
  const [nextPage, setNextPage] = useState(0); const [hasMore, setHasMore] = useState(false);
  const [counts, setCounts] = useState({});
  const [loading, setLoading] = useState(true); const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState(''); const [moreError, setMoreError] = useState('');
  const [reload, setReload] = useState(0);
  const listRef = useRef(null); const requestRef = useRef(0); const loadingMoreRef = useRef(false);
  const base = readOnly ? '/owner/orders' : '/staff/orders';
  const queryParams = (page) => ({ ...(stage ? { stage } : {}), ...(search.trim() ? { search: search.trim() } : {}), page });

  useEffect(() => {
    let active = true;
    const requestId = requestRef.current + 1; requestRef.current = requestId;
    setLoading(true); setLoadingMore(false); loadingMoreRef.current = false; setError(''); setMoreError(''); setRows([]); setTotal(0); setNextPage(0); setHasMore(false);
    if (listRef.current) listRef.current.scrollTop = 0;
    api.get('/api/shops/orders', { params: queryParams(0) })
      .then(({ data }) => {
        if (!active) return;
        const first = normalizePagedRows(data);
        setRows(first.content); setTotal(first.totalElements); setNextPage(1); setHasMore(first.totalPages > 1);
      })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [stage, search, reload]);

  const loadMore = async () => {
    if (loading || loadingMoreRef.current) return;
    loadingMoreRef.current = true;
    const requestId = requestRef.current;
    setLoadingMore(true);
    try {
      const { data } = await api.get('/api/shops/orders', { params: queryParams(nextPage) });
      if (requestId !== requestRef.current) return;
      const next = normalizePagedRows(data);
      setRows((prev) => {
        const seen = new Set(prev.map((row) => row.id));
        return [...prev, ...next.content.filter((row) => !seen.has(row.id))];
      });
      setTotal(next.totalElements);
      setNextPage((page) => page + 1);
      setHasMore(nextPage + 1 < next.totalPages);
    } catch (reason) {
      if (requestId === requestRef.current) setMoreError(apiErrorMessage(reason, 'More orders could not be loaded.'));
    } finally {
      loadingMoreRef.current = false;
      if (requestId === requestRef.current) setLoadingMore(false);
    }
  };
  const handleScroll = (event) => {
    const el = event.currentTarget;
    if (moreError || !hasMore) return;
    if (el.scrollHeight - el.scrollTop - el.clientHeight < 240) void loadMore();
  };

  useEffect(() => {
    let active = true;
    const term = search.trim();
    setCounts({});
    Promise.all(LAUNDRY_STAGES.map((value) => api.get('/api/shops/orders', { params: { ...(term ? { search: term } : {}), stage: value, page: 0 } })
      .then(({ data }) => [value, normalizePagedRows(data)?.totalElements])
      .catch(() => [value, undefined])))
      .then((entries) => { if (active) setCounts(Object.fromEntries(entries)); });
    return () => { active = false; };
  }, [search, reload]);
  const hasActiveRows = rows.some((row) => row?.stage !== 'CLAIMED' && row?.stage !== 'CANCELLED');
  const refreshFirstPage = () => {
    if (!rows.length) return Promise.resolve();
    const requestId = requestRef.current;
    return api.get('/api/shops/orders', { params: queryParams(0) })
      .then(({ data }) => {
        if (requestId !== requestRef.current) return;
        const first = normalizePagedRows(data);
        const updates = new Map(first.content.map((row) => [row.id, row]));
        setRows((current) => current.map((row) => updates.get(row.id) || row));
      })
      .catch(() => { /* The live stage already updated the visible rows. */ });
  };
  const liveStages = useLiveOrderStatus(rows.map((row) => row.id), {
    enabled: !loading && rows.length > 0 && hasActiveRows,
    onChange: () => { void refreshFirstPage(); },
  });
  const displayRows = applyLiveStages(rows, liveStages);
  const countValues = LAUNDRY_STAGES.map((value) => counts[value]);
  const countsReady = countValues.every((value) => Number.isFinite(value));
  const chipItems = [
    { value: '', label: 'All', count: countsReady ? countValues.reduce((sum, value) => sum + value, 0) : undefined },
    ...LAUNDRY_STAGES.map((value) => ({ value, label: stageName(value), count: Number.isFinite(counts[value]) ? counts[value] : undefined })),
  ];
  const clearFilters = () => { setSearch(''); setStage(''); };
  return <>
    <PageHeader
      eyebrow={readOnly ? 'Owner workspace' : 'Staff workspace'}
      title="Orders"
      description="Create and track orders for your shop."
      action={!readOnly && <Link to="/staff/new-order" className="btn-accent min-h-11 px-4 text-sm"><Plus size={17} />New order</Link>}
    />
    <Card className="mb-5">
      <div className="flex flex-col gap-4">
        <div className="flex flex-wrap items-center gap-3">
          <div className="relative min-w-0 flex-1 sm:max-w-sm">
            <Search size={16} aria-hidden="true" className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" />
            <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Search order code or customer" aria-label="Search by order code or customer name" className="field-input pl-10 pr-10" />
            {search && <button type="button" onClick={() => setSearch('')} aria-label="Clear search" className="interactive-base absolute right-2 top-1/2 grid h-7 w-7 -translate-y-1/2 place-items-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-ink"><X size={15} /></button>}
          </div>
          {readOnly && (
            <label className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
              All stages
              <select value={stage} onChange={(event) => setStage(event.target.value)} aria-label="All stages" className="field-input min-h-10 w-auto py-1.5 text-sm font-medium normal-case tracking-normal">
                <option value="">All stages</option>
                {LAUNDRY_STAGES.map((value) => <option key={value} value={value}>{stageName(value)}</option>)}
              </select>
            </label>
          )}
          <button type="button" onClick={() => setReload((n) => n + 1)} disabled={loading} className="btn-secondary ml-auto min-h-10 px-4 text-sm"><RefreshCw size={16} className={loading ? 'animate-spin' : ''} />Refresh</button>
        </div>
        <FilterChips items={chipItems} value={stage} onChange={setStage} ariaLabel="Filter by laundry stage" />
      </div>
    </Card>
    <ErrorMessage error={error} retry={() => setReload((n) => n + 1)} />
    {loading ? <Loading /> : error ? null : !rows.length ? <EmptyState icon={ClipboardList} title="No orders found" className="mt-5" action={(search || stage) ? <button type="button" onClick={clearFilters} className="btn-secondary min-h-10 px-4 text-sm">Clear filters</button> : undefined}>{search || stage ? 'Try another search or stage filter.' : 'Orders created for this shop will appear here.'}</EmptyState> : <section className="mt-5 overflow-hidden rounded-[26px] border border-line bg-surface shadow-soft">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-5 py-4"><div><h2 className="card-title">Shop orders</h2><p className="mt-0.5 text-xs text-slate-500">{`${total} orders \u00b7 Newest first`}</p></div><span className="text-xs text-slate-500">{rows.length} loaded</span></div>
      <div ref={listRef} onScroll={handleScroll} className="max-h-[68vh] overflow-auto">
        <div className="hidden md:block">
          <table className="data-table min-w-[940px]">
            <caption className="sr-only">Shop orders</caption>
            <thead className="sticky top-0 z-10 bg-surface shadow-[0_1px_0_0_rgba(15,23,42,0.08)]">
              <tr className="border-b border-line">
                <th scope="col" className="px-5 py-3">Order</th>
                <th scope="col" className="px-4 py-3">Created</th>
                <th scope="col" className="px-4 py-3">Service</th>
                <th scope="col" className="px-4 py-3">Stage</th>
                <th scope="col" className="px-4 py-3">Payment</th>
                <th scope="col" className="px-5 py-3 text-right">Total</th>
                <th scope="col" className="w-12 px-3 py-3"><span className="sr-only">Open</span></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line/70">
              {displayRows.map((order) => {
                const href = `${base}/${encodeURIComponent(order.id)}`;
                return (
                  <ClickableOrderRow
                    as="tr"
                    key={order.id}
                    to={href}
                    className="group order-row"
                    aria-label={`Open order ${order.orderCode} for ${order.customerName || 'customer'}`}
                  >
                    <td className="px-5 py-3.5">
                      <span className="rounded font-semibold tabular-nums text-ink">{order.orderCode}</span>
                      <span className="mt-0.5 block truncate text-xs text-slate-500">{order.customerName || 'Customer'}</span>
                    </td>
                    <td className="whitespace-nowrap px-4 py-3.5 text-xs text-slate-500">{dateTime(order.createdAt)}</td>
                    <td className="px-4 py-3.5">
                      <span className="block text-sm text-ink">{order.serviceName || 'Laundry service'}</span>
                      <span className="mt-1.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500"><BillingTag order={order} /><OrderQuantityBadge order={order} /></span>
                    </td>
                    <td className="px-4 py-3.5"><div className="min-w-[248px]"><OrderStepper status={order.stage} variant="compact" stageHistory={order.stageHistory || []} /></div></td>
                    <td className="px-4 py-3.5"><PaymentPill status={order.paymentStatus} /></td>
                    <td className="num whitespace-nowrap px-5 py-3.5 text-sm font-semibold text-ink">{money(order.totalPrice)}</td>
                    <td className="px-3 py-3.5 text-right">
                      <span aria-hidden="true" className="row-chevron inline-flex h-9 w-9 items-center justify-center rounded-full text-slate-400 transition group-hover:bg-brand-50 group-hover:text-brand">
                        <ArrowRight size={16} />
                      </span>
                    </td>
                  </ClickableOrderRow>
                );
              })}
            </tbody>
          </table>
        </div>
        <div className="divide-y divide-line/70 md:hidden">{displayRows.map((order) => (
          <ListRow
            key={order.id}
            to={`${base}/${encodeURIComponent(order.id)}`}
            primary={`${order.orderCode} \u00b7 ${order.customerName || 'Customer'}`}
            secondary={`${dateTime(order.createdAt)} \u00b7 ${order.serviceName || 'Laundry service'}`}
            meta={<span className="block"><span className="flex flex-wrap items-center gap-1.5"><BillingTag order={order} /><OrderQuantityBadge order={order} /></span><span className="mt-2 block w-[240px] max-w-full"><OrderStepper status={order.stage} variant="compact" stageHistory={order.stageHistory || []} /></span></span>}
            status={<><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></>}
            amount={money(order.totalPrice)}
          />
        ))}</div>
        <div className="flex items-center justify-center border-t border-line px-4 py-3 text-xs text-slate-500" role="status">
          {loadingMore ? <span className="inline-flex items-center gap-2"><LoaderCircle size={14} className="animate-spin text-brand" />Loading more orders…</span>
            : moreError ? <button type="button" onClick={() => { setMoreError(''); void loadMore(); }} className="font-semibold text-brand-800 underline underline-offset-2">{moreError} Try again</button>
            : hasMore ? <span className="text-slate-400">Scroll for more</span>
            : <span className="text-slate-400">End of list</span>}
        </div>
      </div>
    </section>}
  </>;
}

export function OrderDetailPage({ readOnly = false }) {
  const { orderId } = useParams(); const location = useLocation(); const navigate = useNavigate();
  const [detail, setDetail] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  const [cashDialog, setCashDialog] = useState(false); const [cancelLinkDialog, setCancelLinkDialog] = useState(false); const [busy, setBusy] = useState(false); const [stageCooldown, setStageCooldown] = useState(false);
  const [editOpen, setEditOpen] = useState(false); const [deleteDialog, setDeleteDialog] = useState(false); const [actionBusy, setActionBusy] = useState(false);
  const [copied, setCopied] = useState(false);
  const [toast, setToast] = useState(location?.state?.toast ? { type: 'success', message: location.state.toast } : null);
  const stageRequestIds = useRef(new Map()); const linkRequestIds = useRef(new Map()); const stageCooldownTimer = useRef(null); const base = readOnly ? '/owner/orders' : '/staff/orders';
  const liveRefreshRef = useRef(() => {});
  useEffect(() => () => { if (stageCooldownTimer.current) window.clearTimeout(stageCooldownTimer.current); }, []);
  useEffect(() => { let active = true; setLoading(true); setError('');
    const fetchDetail = (showLoading) => {
      if (showLoading) setLoading(true);
      return api.get(`/api/shops/orders/${encodeURIComponent(orderId)}`)
        .then(({ data }) => { if (active) setDetail(normalizeOrderDetailResponse(data)); })
        .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
        .finally(() => { if (active && showLoading) setLoading(false); });
    };
    liveRefreshRef.current = () => fetchDetail(false);
    void fetchDetail(true);
    return () => { active = false; liveRefreshRef.current = () => {}; };
  }, [orderId, reload]);
  const apiOrder = detail?.order;
  const liveStages = useLiveOrderStatus(apiOrder ? [apiOrder.id] : [], {
    enabled: Boolean(apiOrder && apiOrder.stage !== 'CLAIMED' && apiOrder.stage !== 'CANCELLED'),
    onChange: () => { void liveRefreshRef.current(); },
  });
  const liveStage = liveStageOrApi(apiOrder, liveStages);
  const order = liveStage && apiOrder && liveStage !== apiOrder.stage ? { ...apiOrder, stage: liveStage } : apiOrder;
  const nextStage = nextLaundryStage(order?.stage); const paid = order?.paymentStatus === 'PAID'; const pendingPayment = order?.paymentStatus === 'PENDING';
  const paymentMethodPreference = order?.paymentMethodPreference || null; const paymentTiming = order?.paymentTiming || 'PAY_AT_CLAIM';
  const paymentDueNow = paymentTiming === 'PAY_NOW' || order?.stage === 'READY';
  const mayRecordPayment = !paid && order?.stage !== 'CLAIMED' && paymentDueNow;
  const { syncExpired, refreshPaymentSync } = usePaymentSync({
    orders: order ? [order] : [],
    syncUrl: () => `/api/shops/orders/${encodeURIComponent(orderId)}/payments/paypal-sync`,
    onPaid: () => {
      setDetail((current) => current?.order ? { ...current, order: { ...current.order, paymentStatus: 'PAID', paymentMethod: 'PAYPAL' } } : current);
      setToast({ type: 'success', message: 'Payment received.' });
      setReload((n) => n + 1);
    },
  });
  const advance = async () => {
    if (!order?.stage || !nextStage || stageCooldown) return;
    setBusy(true);
    try {
      const key = `${orderId}:${order.stage}`; let clientRequestId = stageRequestIds.current.get(key);
      if (!clientRequestId) { clientRequestId = createClientRequestId(); stageRequestIds.current.set(key, clientRequestId); }
      const { data } = await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/advance`, { expectedStage: order.stage, clientRequestId });
      stageRequestIds.current.delete(key);
      const updatedOrder = data?.order || data;
      setDetail((current) => current ? { ...current, order: { ...current.order, ...updatedOrder }, history: data?.history || current.history } : current);
      setToast({ type: 'success', message: `Order ${updatedOrder.orderCode || order.orderCode} moved to ${stageName(updatedOrder.stage)}.` });
      void api.get(`/api/shops/orders/${encodeURIComponent(orderId)}`)
        .then(({ data: refreshed }) => setDetail(normalizeOrderDetailResponse(refreshed)))
        .catch(() => { /* The advance response already updated the view. */ });
      setStageCooldown(true);
      if (stageCooldownTimer.current) window.clearTimeout(stageCooldownTimer.current);
      stageCooldownTimer.current = window.setTimeout(() => { setStageCooldown(false); stageCooldownTimer.current = null; }, 700);
    } catch (reason) { setToast({ type: 'error', message: apiErrorMessage(reason) }); } finally { setBusy(false); }
  };
  const recordCashPayment = async () => { setBusy(true); try { const { data } = await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/payments/cash`); setCashDialog(false); setToast({ type: 'success', message: `Cash payment recorded for ${data.orderCode}.` }); setReload((n) => n + 1); } catch (reason) { throw new Error(apiErrorMessage(reason)); } finally { setBusy(false); } };
  const sharePayPalLink = async () => {
    setBusy(true);
    const key = `${orderId}:${order?.totalPrice}:${paymentTiming}`;
    try {
      let clientRequestId = linkRequestIds.current.get(key);
      if (!clientRequestId) { clientRequestId = createClientRequestId(); linkRequestIds.current.set(key, clientRequestId); }
      const { data } = await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/payments/paypal-order`, { clientRequestId });
      setToast({ type: 'success', message: `PayPal payment link is ready to share for ${data.order?.orderCode || order?.orderCode}.` });
      setReload((n) => n + 1);
    } catch (reason) {
      linkRequestIds.current.delete(key);
      setToast({ type: 'error', message: apiErrorMessage(reason, 'PayPal payment link could not be created.') });
    }
    finally { setBusy(false); }
  };
  const copyPayPalLink = async (url) => {
    if (!url || typeof navigator === 'undefined' || !navigator.clipboard?.writeText) return;
    try {
      await navigator.clipboard.writeText(url);
      setCopied(true);
      setToast({ type: 'success', message: 'PayPal payment link copied.' });
      setTimeout(() => setCopied(false), 2500);
    } catch {
      setToast({ type: 'error', message: 'Could not copy link. Copy it from the link below.' });
    }
  };
  const cancelPaymentLink = async () => { setBusy(true); try { await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/payments/cancel-link`); setCancelLinkDialog(false); setToast({ type: 'success', message: `Pending online payment cancelled for ${order?.orderCode}.` }); setReload((n) => n + 1); } catch (reason) { throw new Error(apiErrorMessage(reason)); } finally { setBusy(false); } };
  const availability = orderActionAvailability(order);
  const handleOrderSaved = (updated) => {
    setEditOpen(false);
    if (updated) setDetail((current) => current?.order ? { ...current, order: { ...current.order, ...updated } } : current);
    setToast({ type: 'success', message: `Order ${updated?.orderCode || order?.orderCode} was updated.` });
    setReload((n) => n + 1);
  };
  const deleteOrder = async (payload) => {
    setActionBusy(true);
    try {
      await api.delete(`/api/shops/orders/${encodeURIComponent(orderId)}`, { data: payload });
      setDeleteDialog(false);
      navigate(base, { state: { toast: `Order ${order?.orderCode} was deleted.` } });
    } catch (reason) {
      throw new Error(apiErrorMessage(reason, 'The order could not be deleted.'));
    } finally {
      setActionBusy(false);
    }
  };
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeader
      eyebrow={readOnly ? 'Owner workspace' : 'Staff workspace'}
      title={order?.orderCode || 'Order details'}
      description={readOnly ? 'Order details are read-only for owners.' : 'Review order preferences, payment status, and laundry progress.'}
      action={<Link to={base} className="btn-secondary min-h-10 px-3 text-sm"><ArrowLeft size={16} />Orders</Link>}
    />
    <ErrorMessage error={error} retry={() => setReload((n) => n + 1)} />
    {loading ? <Loading label={'Loading order details\u2026'} /> : error ? null : !order ? <EmptyState icon={ClipboardList} title="Order not found" /> : <>
      <div className="space-y-5">
        <Card title="Customer" action={<div className="flex flex-wrap gap-2"><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></div>}>
          <p className="mt-1 text-xl font-semibold text-ink">{order.customerName || 'Customer'}</p>
          <p className="mt-1 text-sm text-slate-500">{order.mobile || '\u2014'}</p>
          {order.customerUserId && <p className="mt-3 inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800"><BadgeCheck size={13} />Linked customer account</p>}
          <p className="mt-4 text-xs text-slate-400">Created {dateTime(order.createdAt)}</p>
        </Card>
        {!readOnly && (!availability.lockReason || editOpen) && <Card title={editOpen ? `Edit ${order.orderCode}` : 'Order actions'}>
          {editOpen
            ? <div className="mt-4"><EditOrderForm order={order} invoice={detail?.invoice} onSaved={handleOrderSaved} onCancel={() => setEditOpen(false)} /></div>
            : <div className="mt-4 flex flex-wrap items-center gap-3">
              <button type="button" onClick={() => setEditOpen(true)} className="inline-flex min-h-11 items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-semibold text-slate-700 hover:bg-slate-50"><Pencil size={16} />Edit order</button>
              <button type="button" onClick={() => setDeleteDialog(true)} className="inline-flex min-h-11 items-center gap-2 rounded-xl border border-rose-200 bg-rose-50 px-4 text-sm font-semibold text-rose-800 hover:bg-rose-100"><Trash2 size={16} />Delete order</button>
              <p className="w-full text-xs leading-5 text-slate-500">Only orders that are not paid or claimed can be edited or deleted. Totals are recalculated from current catalog prices.</p>
            </div>}
        </Card>}
        {!readOnly && availability.lockReason && <Card title="Order actions">
          <p className="mt-4 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">{availability.lockReason}</p>
        </Card>}
        <Card title="Order status">
          <p className="mt-4 text-sm text-slate-500">Current stage: <span className="font-semibold text-ink">{stageName(order.stage)}</span></p>
          <div className="mt-5"><OrderStepper status={order.stage} variant="detail" stageHistory={detail?.history || []} showStaffName /></div>
          {readOnly ? <p className="mt-4 text-sm leading-6 text-slate-500">Owner order access is read-only.</p> : <div className="mt-6 flex flex-wrap gap-3">
            {nextStage ? <button type="button" disabled={busy || stageCooldown || (nextStage === 'CLAIMED' && !paid)} onClick={() => void advance()} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">{busy && !stageCooldown ? <LoaderCircle size={16} className="animate-spin" /> : null}{nextStage === 'CLAIMED' && !paid ? 'Payment required before claim' : busy && !stageCooldown ? 'Saving…' : `Move to ${stageName(nextStage)}`}</button> : <p className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">This order has reached the final stage: Claimed.</p>}
          </div>}
        </Card>
        <OrderSummaryCard
          order={order}
          mode={readOnly ? 'owner' : 'staff'}
          invoice={detail?.invoice}
          paymentActions={!readOnly && <>
            {pendingPayment && <p className="w-full text-xs text-slate-500">{order?.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link' : 'Share this link or QR code with the customer to pay'} {money(Number(order.paymentAmountCentavos || 0) / 100)}.</p>}
            {pendingPayment && order.paymentLinkUrl && order?.paymentMethod !== 'PAYMONGO' && <>
              <div className="flex w-full flex-wrap items-center gap-3"><a className="inline-flex items-center gap-1 text-sm font-semibold text-brand underline" href={order.paymentLinkUrl} target="_blank" rel="noopener noreferrer">Customer PayPal link <ExternalLink size={14} /></a><button type="button" onClick={() => void copyPayPalLink(order.paymentLinkUrl)} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50">{copied ? <Check size={13} className="text-emerald-600" /> : <Copy size={13} />}{copied ? 'Copied' : 'Copy link'}</button></div>
              <div className="inline-flex rounded-xl border border-slate-100 bg-white p-3"><QRCodeSVG value={order.paymentLinkUrl} size={144} level="M" /></div>
            </>}
            {pendingPayment && order?.paymentMethod !== 'PAYMONGO' && <p className="w-full text-xs text-slate-500">This order updates to Paid automatically once the customer pays.</p>}
            {pendingPayment && order?.paymentMethod !== 'PAYMONGO' && syncExpired && <div className="flex w-full flex-wrap items-center gap-2 text-xs text-slate-500"><span>Automatic payment checks paused.</span><button type="button" onClick={refreshPaymentSync} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 font-semibold text-slate-700 hover:bg-slate-50"><RefreshCw size={13} />Refresh</button></div>}
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'ONLINE' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={sharePayPalLink} className="min-h-11 rounded-xl border border-sky-200 bg-sky-50 px-4 text-sm font-semibold text-sky-800 hover:bg-sky-100 disabled:opacity-50">{busy ? 'Generating link\u2026' : 'Share PayPal payment link'}</button>}
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment</button>}
            {pendingPayment && <button type="button" disabled={busy} onClick={() => setCancelLinkDialog(true)} className="min-h-11 rounded-xl border border-rose-200 bg-rose-50 px-4 text-sm font-semibold text-rose-800 disabled:opacity-50">Cancel pending payment</button>}
            {pendingPayment && (paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && mayRecordPayment && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment instead</button>}
          </>}
        />
        {(detail?.priceLog || []).length > 0 && <Card title="Price log">
          <ul className="divide-y divide-line/70">{detail.priceLog.map((entry, index) => <li key={entry.id || index} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm"><span className="font-medium text-ink">{money(entry.previousPrice)} <span className="text-slate-400">→</span> {money(entry.newPrice)}</span><span className="text-xs text-slate-500">{entry.changedByName || 'Staff'}{entry.changedAt ? ` \u00b7 ${dateTime(entry.changedAt)}` : ''}</span></li>)}</ul>
        </Card>}
        {(detail?.audit || []).length > 0 && <Card title="Edit history">
          <ul className="divide-y divide-line/70">{detail.audit.map((entry, index) => <li key={entry.id || index} className="py-3 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-semibold text-ink">{entry.action === 'DELETE' ? 'Order deleted' : 'Order edited'}</span>
              <span className="text-xs text-slate-500">{entry.changedByName || 'Staff'}{entry.changedAt ? ` \u00b7 ${dateTime(entry.changedAt)}` : ''}</span>
            </div>
            {entry.reason && <p className="mt-1 text-xs text-slate-600">Reason: {entry.reason}</p>}
            {entry.changes.length > 0 && <ul className="mt-2 space-y-1 text-xs leading-5 text-slate-600">{entry.changes.map((change, changeIndex) => <li key={`${change.field}-${changeIndex}`}><span className="font-semibold text-slate-700">{change.field}</span>: {change.previousValue || '—'} <span className="text-slate-400">→</span> {change.newValue || '—'}</li>)}</ul>}
          </li>)}</ul>
        </Card>}
      </div>
      {detail?.invoice && <div className="mt-5"><InvoiceSection invoice={detail.invoice} order={order} /></div>}
    </>}
    {cancelLinkDialog && order && <ConfirmDialog title={`Cancel the pending online payment for ${order.orderCode}?`} message="The pending online payment will be cancelled and the order will return to Unpaid." confirmLabel="Cancel pending payment" cancelLabel="Keep pending" tone="danger" loading={busy} onConfirm={cancelPaymentLink} onCancel={() => setCancelLinkDialog(false)} formatError={apiErrorMessage} />}
    {cashDialog && order && <ConfirmDialog title="Record cash payment?" message={`Mark order ${order.orderCode} as paid in cash?${pendingPayment ? ' This will archive and supersede the pending online link.' : ''} This cannot be undone.`} confirmLabel="Record payment" cancelLabel="Cancel" tone="default" loading={busy} onConfirm={recordCashPayment} onCancel={() => setCashDialog(false)} formatError={apiErrorMessage} />}
    {deleteDialog && order && <DeleteOrderDialog order={order} loading={actionBusy} onConfirm={deleteOrder} onCancel={() => setDeleteDialog(false)} formatError={apiErrorMessage} />}
  </>;
}
