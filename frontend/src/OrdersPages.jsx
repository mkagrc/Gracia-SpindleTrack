import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, BadgeCheck, Check, ClipboardList, Copy, ExternalLink, LoaderCircle, Navigation, Plus, RefreshCw, Search, Shirt, ShoppingBag, Star, X } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import ConfirmDialog from './ConfirmDialog.jsx';
import Toast from './Toast.jsx';
import OrderStatusTracker, { stageDisplayLabel } from './components/OrderStatusTracker.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';
import { isPayPalCheckoutEligible, normalizeOrderDetailResponse, normalizePagedRows } from './orderPageData.js';
import { formatDateTime, formatOrderPaymentMethod, formatPaymentMethod, formatPeso } from './formatters.js';
import { savePendingPayPalOrder } from './paypalSession.js';
import usePaymentSync from './usePaymentSync.js';
import { QRCodeSVG } from 'qrcode.react';
import NewOrderForm, { NewOrderHeading } from './NewOrderForm.jsx';
import InvoiceSection from './InvoiceSection.jsx';
import { formatOrderQuantity, quantityInputRules, previewOrderTotal } from './orderPricing.js';
import { BillingTag, Card, CountUp, EmptyState, FilterChips, ListRow, PageHeader, PaymentBadge, StageBadge, StatCard } from './components/BentoUI.jsx';
import { pickLatestOrder, stageHeadline, summarizeCounts } from './homeDashboard.js';
import { nearMeShopTarget, shopSearchTarget } from './welcomeSearch.js';
import { CEBU_MUNICIPALITIES } from './cebuMunicipalities.js';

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
          <table className="data-table min-w-[760px]">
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
              {rows.map((order) => {
                const href = `${base}/${encodeURIComponent(order.id)}`;
                return (
                  <tr key={order.id} className="group">
                    <td className="px-5 py-3.5">
                      <Link to={href} className="rounded font-semibold tabular-nums text-ink transition hover:text-brand-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-300">{order.orderCode}</Link>
                      <span className="mt-0.5 block truncate text-xs text-slate-500">{order.customerName || 'Customer'}</span>
                    </td>
                    <td className="whitespace-nowrap px-4 py-3.5 text-xs text-slate-500">{dateTime(order.createdAt)}</td>
                    <td className="px-4 py-3.5">
                      <span className="block text-sm text-ink">{order.serviceName || 'Laundry service'}</span>
                      <span className="mt-1.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500"><BillingTag order={order} /><OrderQuantityBadge order={order} /></span>
                    </td>
                    <td className="px-4 py-3.5"><StagePill stage={order.stage} /></td>
                    <td className="px-4 py-3.5"><PaymentPill status={order.paymentStatus} /></td>
                    <td className="num whitespace-nowrap px-5 py-3.5 text-sm font-semibold text-ink">{money(order.totalPrice)}</td>
                    <td className="px-3 py-3.5 text-right">
                      <Link to={href} aria-label={`Open order ${order.orderCode}`} className="row-chevron inline-flex h-9 w-9 items-center justify-center rounded-full text-slate-400 transition group-hover:bg-brand-50 group-hover:text-brand focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-300">
                        <ArrowRight size={16} aria-hidden="true" />
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        <div className="divide-y divide-line/70 md:hidden">{rows.map((order) => (
          <ListRow
            key={order.id}
            to={`${base}/${encodeURIComponent(order.id)}`}
            primary={`${order.orderCode} \u00b7 ${order.customerName || 'Customer'}`}
            secondary={`${dateTime(order.createdAt)} \u00b7 ${order.serviceName || 'Laundry service'}`}
            meta={<span className="flex flex-wrap items-center gap-1.5"><BillingTag order={order} /><OrderQuantityBadge order={order} /></span>}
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

export function StaffOrdersPage() { return <OrdersListPage />; }
export function OwnerOrdersPage() { return <OrdersListPage readOnly />; }

export function NewOrderPage() { return <><NewOrderHeading /><NewOrderForm /></>; }

export function OrderDetailPage({ readOnly = false }) {
  const { orderId } = useParams(); const location = useLocation();
  const [detail, setDetail] = useState(null); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  const [cashDialog, setCashDialog] = useState(false); const [cancelLinkDialog, setCancelLinkDialog] = useState(false); const [busy, setBusy] = useState(false); const [stageCooldown, setStageCooldown] = useState(false);
  const [copied, setCopied] = useState(false);
  const [toast, setToast] = useState(location?.state?.toast ? { type: 'success', message: location.state.toast } : null);
  const stageRequestIds = useRef(new Map()); const linkRequestIds = useRef(new Map()); const stageCooldownTimer = useRef(null); const base = readOnly ? '/owner/orders' : '/staff/orders';
  useEffect(() => () => { if (stageCooldownTimer.current) window.clearTimeout(stageCooldownTimer.current); }, []);
  useEffect(() => { let active = true; setLoading(true); setError('');
    api.get(`/api/shops/orders/${encodeURIComponent(orderId)}`).then(({ data }) => { if (active) setDetail(normalizeOrderDetailResponse(data)); })
      .catch((reason) => { if (active) setError(apiErrorMessage(reason)); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [orderId, reload]);
  const order = detail?.order; const nextStage = nextLaundryStage(order?.stage); const paid = order?.paymentStatus === 'PAID'; const pendingPayment = order?.paymentStatus === 'PENDING';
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
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <PageHeader
      eyebrow={readOnly ? 'Owner workspace' : 'Staff workspace'}
      title={order?.orderCode || 'Order details'}
      description={readOnly ? 'Order details are read-only for owners.' : 'Review order preferences, payment status, and laundry progress.'}
      action={<Link to={base} className="btn-secondary min-h-10 px-3 text-sm"><ArrowLeft size={16} />Orders</Link>}
    />
    <ErrorMessage error={error} retry={() => setReload((n) => n + 1)} />
    {loading ? <Loading label={'Loading order details\u2026'} /> : error ? null : !order ? <EmptyState icon={ClipboardList} title="Order not found" /> : <>
      <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1fr)_minmax(0,.92fr)]">
        <div className="space-y-5">
          <Card title="Customer" action={<div className="flex flex-wrap gap-2"><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></div>}>
            <p className="mt-1 text-xl font-semibold text-ink">{order.customerName || 'Customer'}</p>
            <p className="mt-1 text-sm text-slate-500">{order.mobile || '\u2014'}</p>
            {order.customerUserId && <p className="mt-3 inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800"><BadgeCheck size={13} />Linked customer account</p>}
            <p className="mt-4 text-xs text-slate-400">Created {dateTime(order.createdAt)}</p>
          </Card>
          <Card title="Service">
            <dl className="grid gap-4 sm:grid-cols-3">
              <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Service</dt><dd className="mt-1 font-semibold text-ink">{order.serviceName || '\u2014'}</dd></div>
              <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Quantity</dt><dd className="mt-1 font-semibold text-ink"><OrderQuantityBadge order={order} /></dd></div>
              <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Total price</dt><dd className="mt-1 text-lg font-semibold text-ink">{money(order.totalPrice)}</dd></div>
            </dl>
            {order.notes && <div className="mt-4 rounded-2xl bg-slate-50 p-4"><p className="text-xs font-semibold uppercase text-slate-400">Notes</p><p className="mt-1 whitespace-pre-wrap text-sm">{order.notes}</p></div>}
          </Card>
          <Card title="Payment">
            <p className="text-sm font-medium text-ink">{paid ? `Paid by ${order.paymentMethod ? formatOrderPaymentMethod(order) : '\u2014'}` : pendingPayment ? (order?.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link pending' : 'PayPal payment pending (waiting for customer)') : 'Unpaid \u2014 payment due'}</p>
            <div className="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-xs text-slate-500"><span>Chosen method: {paymentMethodPreference === 'ONLINE' ? 'Online payment (PayPal)' : paymentMethodPreference === 'CASH' ? 'Cash' : 'Not specified (both available)'}</span><span>Timing: {paymentTiming === 'PAY_AT_CLAIM' ? 'Pay when claiming the laundry' : 'Pay now'}</span></div>
            {pendingPayment && <><p className="mt-2 text-xs text-slate-500">{order?.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link' : 'Share this link or QR code with the customer to pay'} {money(Number(order.paymentAmountCentavos || 0) / 100)}.</p>{order.paymentLinkUrl && order?.paymentMethod !== 'PAYMONGO' && <><div className="mt-2 flex flex-wrap items-center gap-3"><a className="inline-flex items-center gap-1 text-sm font-semibold text-brand underline" href={order.paymentLinkUrl} target="_blank" rel="noopener noreferrer">Customer PayPal link <ExternalLink size={14} /></a><button type="button" onClick={() => void copyPayPalLink(order.paymentLinkUrl)} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50">{copied ? <Check size={13} className="text-emerald-600" /> : <Copy size={13} />}{copied ? 'Copied' : 'Copy link'}</button></div><div className="mt-3 inline-flex rounded-xl border border-slate-100 bg-white p-3"><QRCodeSVG value={order.paymentLinkUrl} size={144} level="M" /></div></>}</>}
            {paid && <><p className="mt-2 text-xs text-slate-500">Paid {dateTime(order.paidAt)}</p>{order.paidByName && <p className="mt-1 text-xs text-slate-500">Recorded by {order.paidByName}</p>}</>}
            {pendingPayment && order?.paymentMethod !== 'PAYMONGO' && <p className="mt-2 text-xs text-slate-500">This order updates to Paid automatically once the customer pays.</p>}
            {pendingPayment && order?.paymentMethod !== 'PAYMONGO' && syncExpired && <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-slate-500"><span>Automatic payment checks paused.</span><button type="button" onClick={refreshPaymentSync} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 font-semibold text-slate-700 hover:bg-slate-50"><RefreshCw size={13} />Refresh</button></div>}
          </Card>
          {(detail?.priceLog || []).length > 0 && <Card title="Price log">
            <ul className="divide-y divide-line/70">{detail.priceLog.map((entry, index) => <li key={entry.id || index} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm"><span className="font-medium text-ink">{money(entry.previousPrice)} <span className="text-slate-400">\u2192</span> {money(entry.newPrice)}</span><span className="text-xs text-slate-500">{entry.changedByName || 'Staff'}{entry.changedAt ? ` \u00b7 ${dateTime(entry.changedAt)}` : ''}</span></li>)}</ul>
          </Card>}
        </div>
        <Card title="Order status">
          <p className="mt-4 text-sm text-slate-500">Current stage: <span className="font-semibold text-ink">{stageName(order.stage)}</span></p>
          <div className="mt-5"><OrderStatusTracker stageHistory={detail?.history || []} currentStage={order.stage} showStaffName /></div>
          {readOnly ? <p className="mt-5 text-sm leading-6 text-slate-500">Owner order access is read-only.</p> : <div className="mt-6 flex flex-wrap gap-3">
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'ONLINE' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={sharePayPalLink} className="min-h-11 rounded-xl border border-sky-200 bg-sky-50 px-4 text-sm font-semibold text-sky-800 hover:bg-sky-100 disabled:opacity-50">{busy ? 'Generating link\u2026' : 'Share PayPal payment link'}</button>}
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment</button>}
            {pendingPayment && <><button type="button" disabled={busy} onClick={() => setCancelLinkDialog(true)} className="min-h-11 rounded-xl border border-rose-200 bg-rose-50 px-4 text-sm font-semibold text-rose-800 disabled:opacity-50">Cancel pending payment</button>{(paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && mayRecordPayment && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment instead</button>}</>}
            {nextStage ? <button type="button" disabled={busy || stageCooldown || (nextStage === 'CLAIMED' && !paid)} onClick={() => void advance()} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">{busy && !stageCooldown ? <LoaderCircle size={16} className="animate-spin" /> : null}{nextStage === 'CLAIMED' && !paid ? 'Payment required before claim' : busy && !stageCooldown ? 'Saving…' : `Move to ${stageName(nextStage)}`}</button> : <p className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">This order has reached the final stage: Claimed.</p>}
          </div>}
        </Card>
      </div>
      {detail?.invoice && <div className="mt-5"><InvoiceSection invoice={detail.invoice} order={order} /></div>}
    </>}
    {cancelLinkDialog && order && <ConfirmDialog title={`Cancel the pending online payment for ${order.orderCode}?`} message="The pending online payment will be cancelled and the order will return to Unpaid." confirmLabel="Cancel pending payment" cancelLabel="Keep pending" tone="danger" loading={busy} onConfirm={cancelPaymentLink} onCancel={() => setCancelLinkDialog(false)} formatError={apiErrorMessage} />}
    {cashDialog && order && <ConfirmDialog title="Record cash payment?" message={`Mark order ${order.orderCode} as paid in cash?${pendingPayment ? ' This will archive and supersede the pending online link.' : ''} This cannot be undone.`} confirmLabel="Record payment" cancelLabel="Cancel" tone="default" loading={busy} onConfirm={recordCashPayment} onCancel={() => setCashDialog(false)} formatError={apiErrorMessage} />}
  </>;
}
function HeroStageTracker({ stage }) {
  const activeIndex = LAUNDRY_STAGES.indexOf(stage);
  const labels = ['Pending', 'Washing', 'Drying', 'Folding', 'Ready', 'Claimed'];
  return (
    <div className="relative mt-6">
      <span aria-hidden="true" className="absolute left-[8%] right-[8%] top-[6px] h-px bg-white/20" />
      <ol aria-label={`Laundry progress: ${stageName(stage)}`} className="relative grid grid-cols-6 gap-1">
        {LAUNDRY_STAGES.map((value, index) => {
          const state = activeIndex < 0 ? 'future' : index < activeIndex ? 'completed' : index === activeIndex ? 'current' : 'future';
          return (
            <li key={value} className="min-w-0 text-center" aria-current={state === 'current' ? 'step' : undefined}>
              <span className={`mx-auto block h-3 w-3 rounded-full border ${state === 'completed' ? 'border-white bg-white' : state === 'current' ? 'border-gold bg-gold' : 'border-white/40 bg-transparent'}`} />
              <span className={`mt-2 block truncate text-[10px] ${state === 'current' ? 'font-semibold text-gold' : state === 'completed' ? 'text-white/80' : 'text-white/45'}`}>{labels[index]}</span>
            </li>
          );
        })}
      </ol>
    </div>
  );
}

export function CustomerOrdersPage({ customerName = '' }) {
  const navigate = useNavigate();
  const [result, setResult] = useState(null); const [page, setPage] = useState(0); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [payError, setPayError] = useState(''); const [payingOrderId, setPayingOrderId] = useState(''); const [reload, setReload] = useState(0); const [toast, setToast] = useState(null); const [municipality, setMunicipality] = useState('');
  const payRequestIds = useRef(new Map());
  const pollingStoppedRef = useRef(false);
  useEffect(() => {
    let active = true;
    pollingStoppedRef.current = false;
    const fetchOrders = (showLoading = false) => {
      if (pollingStoppedRef.current) return Promise.resolve();
      if (showLoading) setLoading(true);
      setError('');
      return api.get('/api/me/orders', { params: { page } })
        .then(({ data }) => { if (active) { const nextResult = normalizePagedRows(data); setResult(nextResult); const nextRows = Array.isArray(nextResult?.content) ? nextResult.content : []; pollingStoppedRef.current = nextRows.length > 0 && nextRows.every((row) => row?.stage === 'CLAIMED'); } })
        .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
        .finally(() => { if (active && showLoading) setLoading(false); });
    };
    void fetchOrders(true);
    const refreshVisible = () => { if (typeof document === 'undefined' || document.visibilityState !== 'visible') return; void fetchOrders(false); };
    const timer = window.setInterval(refreshVisible, 10_000);
    document.addEventListener('visibilitychange', refreshVisible);
    return () => { active = false; window.clearInterval(timer); document.removeEventListener('visibilitychange', refreshVisible); };
  }, [page, reload]);
  const rows = Array.isArray(result?.content) ? result.content : []; const total = result?.totalElements ?? 0; const pages = Math.max(1, result?.totalPages || 1); const firstName = customerName.trim().split(/\s+/)[0] || 'there';
  const [ratedOrders, setRatedOrders] = useState({});
  useEffect(() => {
    const claimed = rows.filter((row) => row?.stage === 'CLAIMED' && row?.id);
    if (!claimed.length) { setRatedOrders({}); return undefined; }
    let active = true;
    void Promise.all(claimed.map((row) => (
      api.get(`/api/me/orders/${encodeURIComponent(row.id)}/rating`)
        .then(({ data }) => [row.id, Boolean(data && typeof data === 'object' && data.stars)])
        .catch(() => [row.id, true])
    ))).then((entries) => { if (active) setRatedOrders(Object.fromEntries(entries)); });
    return () => { active = false; };
  }, [result]);
  const latest = pickLatestOrder(rows);
  const counts = summarizeCounts(rows);
  const statsLoading = loading && result === null;
  const { syncExpired, refreshPaymentSync } = usePaymentSync({
    orders: rows,
    syncUrl: (row) => `/api/me/orders/${encodeURIComponent(row.id)}/payments/paypal-sync`,
    onPaid: () => { setToast({ type: 'success', message: 'Payment received.' }); setReload((n) => n + 1); },
  });
  const payWithPayPal = async (order) => {
    if (!order?.id) return;
    setPayingOrderId(order.id);
    setPayError('');
    try {
      let clientRequestId = payRequestIds.current.get(order.id);
      if (!clientRequestId) { clientRequestId = createClientRequestId(); payRequestIds.current.set(order.id, clientRequestId); }
      const { data } = await api.post(`/api/me/orders/${encodeURIComponent(order.id)}/payments/paypal-order`, { clientRequestId });
      const approvalUrl = data.approvalUrl || data.paymentLinkUrl;
      const paypalOrderId = data.paypalOrderId || data.paymentLinkId;
      savePendingPayPalOrder(typeof window !== 'undefined' ? window.sessionStorage : null, {
        flow: 'customer',
        orderId: order.id,
        orderCode: order.orderCode || '',
        paypalOrderId,
      });
      if (approvalUrl && typeof window !== 'undefined') {
        window.location.assign(approvalUrl);
        return;
      }
      setPayError('PayPal checkout link is unavailable. Please try again.');
    } catch (reason) {
      payRequestIds.current.delete(order.id);
      setPayError(apiErrorMessage(reason, 'PayPal checkout could not be started.'));
    } finally {
      setPayingOrderId('');
    }
  };
  const findShop = (event) => { event.preventDefault(); navigate(shopSearchTarget(municipality)); };
  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <section className="dashboard-hero">
      <span aria-hidden="true" className="directory-orb directory-orb-1" />
      <span aria-hidden="true" className="directory-orb directory-orb-2" />
      <div className="relative flex flex-col gap-6 lg:flex-row lg:items-end lg:justify-between">
        <div className="min-w-0">
          <p className="dashboard-eyebrow">Customer workspace</p>
          <h1 className="mt-3 text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl">Welcome back, {firstName}.</h1>
          <p className="mt-2 max-w-xl text-sm leading-6 text-white/70">Here is where your laundry stands today.</p>
          <Link to={shopSearchTarget()} className="btn-customer mt-5 inline-flex min-h-10 px-4 text-sm">
            <Search size={15} aria-hidden="true" />Find a shop
          </Link>
        </div>
        <div className="grid shrink-0 grid-cols-2 gap-3 sm:gap-4">
          <div className="hero-mini-stat">
            <span className="hero-mini-icon" aria-hidden="true"><LoaderCircle size={16} className={loading ? 'animate-spin' : ''} /></span>
            <p className="hero-mini-label">Active orders</p>
            <p className="hero-mini-value">{statsLoading ? '\u2014' : <CountUp value={counts.active} format={(value) => String(Math.round(value))} />}</p>
          </div>
          <div className="hero-mini-stat">
            <span className="hero-mini-icon" aria-hidden="true"><ShoppingBag size={16} /></span>
            <p className="hero-mini-label">Ready for pickup</p>
            <p className="hero-mini-value">{statsLoading ? '\u2014' : <CountUp value={counts.ready} format={(value) => String(Math.round(value))} />}</p>
          </div>
        </div>
      </div>
    </section>

    {statsLoading ? (
      <section aria-busy="true" aria-label="Loading your latest order" className="latest-order-card mt-6">
        <div className="latest-order-main">
          <div className="h-4 w-44 rounded-full bg-white/20" />
          <div className="mt-4 h-10 w-2/3 rounded-xl bg-white/20" />
          <div className="mt-3 h-4 w-52 rounded-full bg-white/10" />
        </div>
        <div className="latest-order-side"><div className="h-2 w-full rounded-full bg-white/15" /></div>
      </section>
    ) : latest ? (
      <section aria-labelledby="latest-order-heading" className="latest-order-card mt-6">
        <div className="latest-order-main">
          <span className="latest-order-pill">Latest order · {latest.shopName || 'Laundry shop'}</span>
          <h2 id="latest-order-heading" className="mt-3 text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl">{stageHeadline(latest.stage)}</h2>
          <p className="mt-2 text-sm text-white/70">{latest.orderCode} · {latest.serviceName || 'Laundry service'}</p>
          <div className="mt-6 flex flex-col gap-4 border-t border-white/15 pt-5 sm:flex-row sm:items-end sm:justify-between">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-white/55">Total</p>
              <p className="mt-1 text-3xl font-extrabold tabular-nums text-white">{formatPeso(latest.totalPrice)}</p>
            </div>
            <div className="flex flex-col gap-2.5 sm:flex-row sm:flex-wrap sm:items-center">
              <PaymentPill status={latest.paymentStatus} />
              {isPayPalCheckoutEligible(latest) && (
                <button type="button" disabled={Boolean(payingOrderId)} onClick={() => void payWithPayPal(latest)} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-full bg-white px-4 text-sm font-semibold text-[#0A1F3C] shadow-sm transition hover:bg-white/90 disabled:opacity-60">
                  {payingOrderId === latest.id ? <LoaderCircle size={15} className="animate-spin" aria-hidden="true" /> : <ExternalLink size={15} aria-hidden="true" />}
                  {payingOrderId === latest.id ? 'Opening PayPal…' : 'Pay with PayPal'}
                </button>
              )}
              <Link to={`/customer/orders/${encodeURIComponent(latest.id)}`} className="glass-pill group inline-flex min-h-10 items-center justify-center gap-1.5 rounded-full border border-white/30 px-4 text-sm font-semibold text-white">
                View order details <ArrowRight size={15} aria-hidden="true" className="transition-transform group-hover:translate-x-0.5" />
              </Link>
            </div>
          </div>
        </div>
        <div className="latest-order-side">
          <p className="text-[11px] font-bold uppercase tracking-[0.14em] text-cyan-200">Laundry progress</p>
          <HeroStageTracker stage={latest.stage} />
        </div>
      </section>
    ) : (
      <section aria-labelledby="latest-order-heading" className="latest-order-card mt-6">
        <div className="latest-order-main">
          <span className="latest-order-pill">Latest order</span>
          <h2 id="latest-order-heading" className="mt-3 text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl">No orders yet</h2>
          <p className="mt-3 max-w-xl text-sm leading-6 text-white/70">Find a shop near you and drop off your first load.</p>
          <Link to={shopSearchTarget()} className="btn-customer mt-6 inline-flex min-h-10 px-5 text-sm"><Search size={15} aria-hidden="true" />Find a shop</Link>
        </div>
      </section>
    )}

    <div className="mt-6 grid gap-6 xl:grid-cols-[minmax(0,1.85fr)_minmax(0,1fr)]">
      <Card
        id="orders"
        className="min-w-0 scroll-mt-24"
        title={<><span className="block text-[11px] font-bold uppercase tracking-[0.16em] text-[#1D4ED8]">Your laundry</span><span className="mt-1 block">My orders</span></>}
        action={<div className="flex flex-wrap items-center gap-2">{syncExpired && <button type="button" onClick={refreshPaymentSync} className="btn-secondary min-h-9 px-3 text-xs"><RefreshCw size={14} aria-hidden="true" />Payment status</button>}<button type="button" disabled={loading} onClick={() => setReload((n) => n + 1)} className="btn-secondary min-h-9 px-3 text-xs"><RefreshCw size={14} className={loading ? 'animate-spin' : ''} aria-hidden="true" />Refresh</button><Link to="/customer/orders" className="text-xs font-semibold text-[#1D4ED8] hover:text-[#2563EB]">View all</Link></div>}
      >
        <ErrorMessage error={error || payError} retry={error ? () => setReload((n) => n + 1) : undefined} />
        {loading ? <Loading label={'Loading your orders\u2026'} /> : error ? null : !rows.length ? <EmptyState icon={ClipboardList} title="No orders yet." action={<Link to={shopSearchTarget()} className="btn-customer min-h-10 px-4 text-sm">Find a shop</Link>}>When you place an order, ask the shop to attach it using the exact email on your verified SpindleTrack account. It will appear here once linked.</EmptyState> : <>
          <div aria-live="polite" className="mt-1 divide-y divide-line/70">
            {rows.map((order) => (
              <Link key={order.id} to={`/customer/orders/${encodeURIComponent(order.id)}`} className="flex min-h-16 items-center gap-3 rounded-xl px-2 py-3 transition hover:bg-[#F6FAFE]">
                <span className="order-chip" aria-hidden="true"><Shirt size={15} /></span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-semibold tabular-nums text-ink">{order.orderCode}</span>
                  <span className="mt-0.5 block truncate text-xs text-slate-500">{order.shopName || 'Laundry shop'}</span>
                </span>
                <span className="flex shrink-0 flex-wrap items-center justify-end gap-1.5">
                  <StagePill stage={order.stage} />
                  <PaymentPill status={order.paymentStatus} />
                  {order.stage === 'CLAIMED' && ratedOrders[order.id] === false && (
                    <span className="rating-prompt"><Star size={11} aria-hidden="true" />Rate shop</span>
                  )}
                  <span className="ml-1 text-sm font-bold tabular-nums text-ink">{formatPeso(order.totalPrice)}</span>
                </span>
              </Link>
            ))}
          </div>
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4"><p className="text-xs text-slate-500">{`${total} linked order${total === 1 ? '' : 's'} \u00b7 page ${page + 1} of ${pages}`}</p><div className="flex gap-2"><button type="button" disabled={page === 0 || loading} onClick={() => setPage((n) => Math.max(0, n - 1))} className="btn-secondary min-h-9 px-3 text-xs disabled:opacity-40"><ArrowLeft size={13} />Previous</button><button type="button" disabled={page + 1 >= pages || loading} onClick={() => setPage((n) => Math.min(pages - 1, n + 1))} className="btn-secondary min-h-9 px-3 text-xs disabled:opacity-40">Next<ArrowRight size={13} /></button></div></div>
        </>}
      </Card>

      <aside className="space-y-4">
        <section className="find-shop-card">
          <h2 className="text-base font-bold text-ink">Find a laundry shop</h2>
          <p className="mt-1 text-xs leading-5 text-slate-500">Pick your municipality or let your location do the work.</p>
          <form onSubmit={findShop} className="mt-4 space-y-3">
            <label htmlFor="customer-shop-municipality" className="sr-only">Municipality or city</label>
            <select id="customer-shop-municipality" value={municipality} onChange={(event) => setMunicipality(event.target.value)} className="field-input min-h-11 w-full">
              <option value="">Select your municipality / city</option>
              {CEBU_MUNICIPALITIES.map((name) => <option key={name} value={name}>{name}</option>)}
            </select>
            <div className="flex flex-wrap gap-2">
              <button type="submit" className="btn-customer min-h-10 flex-1 px-4 text-sm"><Search size={15} aria-hidden="true" />Find a shop</button>
              <button type="button" onClick={() => navigate(nearMeShopTarget())} className="inline-flex min-h-10 items-center gap-1.5 rounded-full border border-[#BFD8F5] bg-white px-4 text-sm font-semibold text-[#1D4ED8] transition hover:bg-[#EAF2FE]"><Navigation size={14} aria-hidden="true" />Near me</button>
            </div>
          </form>
        </section>
        <section className="quick-links-card">
          <h2 className="text-sm font-bold text-white">Quick links</h2>
          <Link to="/track-order" className="quick-link">Track a walk-in order<ArrowRight size={15} aria-hidden="true" /></Link>
          <Link to="/register-shop" className="quick-link">Register your shop<ArrowRight size={15} aria-hidden="true" /></Link>
        </section>
      </aside>

      <div className="col-span-full rounded-[18px] border border-[#DBEAFE] bg-[#EAF2FE] px-5 py-3.5 text-sm leading-6 text-[#1E3A8A]/80">
        <span className="font-semibold text-ink">Order missing?</span> Account orders appear after shop staff link your verified email. Walk-in orders are tracked separately with the order code and mobile number.
      </div>
    </div>
  </>;

}
