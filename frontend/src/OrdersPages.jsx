import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, BadgeCheck, Check, ClipboardList, Clock3, Copy, Droplets, ExternalLink, LoaderCircle, Package, Plus, RefreshCw, Search, Store } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import ConfirmDialog from './ConfirmDialog.jsx';
import Toast from './Toast.jsx';
import OrderStatusTracker, { stageBadgeClass, stageDisplayLabel, stageVisual } from './components/OrderStatusTracker.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';
import { isPayPalCheckoutEligible, normalizeOrderDetailResponse, normalizePagedRows } from './orderPageData.js';
import { formatDateTime, formatOrderPaymentMethod, formatPaymentMethod, formatPeso } from './formatters.js';
import { savePendingPayPalOrder } from './paypalSession.js';
import { QRCodeSVG } from 'qrcode.react';
import NewOrderForm, { NewOrderHeading } from './NewOrderForm.jsx';
import InvoiceSection from './InvoiceSection.jsx';
import { formatOrderQuantity, quantityInputRules, previewOrderTotal } from './orderPricing.js';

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
function Heading({ eyebrow, title, description, action }) { return <div className="mb-7 flex flex-wrap items-end justify-between gap-4"><div><p className="page-eyebrow">{eyebrow}</p><h1 className="page-title mt-2">{title}</h1>{description && <p className="page-desc mt-2">{description}</p>}</div>{action}</div>; }
function OrderListSkeleton({ label = 'Loading orders\u2026' }) {
  return <div role="status" className="mt-5 overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft">
    <span className="sr-only">{label}</span>
    <div className="flex items-center justify-between border-b border-slate-100 px-5 py-4">
      <div className="space-y-2"><span className="skeleton block h-4 w-32" /><span className="skeleton block h-3 w-24" /></div>
      <span className="skeleton block h-3 w-20" />
    </div>
    <div className="divide-y divide-slate-100">
      {Array.from({ length: 5 }, (_, index) => <div key={index} className="flex flex-wrap items-center justify-between gap-3 px-5 py-4">
        <div className="min-w-0 flex-1 space-y-2"><span className="skeleton block h-4 w-2/3" /><span className="skeleton block h-3 w-1/2" /></div>
        <div className="space-y-2"><span className="skeleton block h-5 w-28" /><span className="skeleton ml-auto block h-4 w-16" /></div>
      </div>)}
    </div>
  </div>;
}
function OrderDetailSkeleton() {
  return <div role="status" className="space-y-5">
    <span className="sr-only">Loading order details\u2026</span>
    <section className="panel p-5 sm:p-7">
      <div className="flex flex-wrap justify-between gap-3">
        <div className="space-y-2"><span className="skeleton block h-3 w-20" /><span className="skeleton block h-6 w-40" /><span className="skeleton block h-4 w-28" /></div>
        <div className="flex gap-2"><span className="skeleton block h-6 w-20 rounded-full" /><span className="skeleton block h-6 w-16 rounded-full" /></div>
      </div>
      <span className="skeleton mt-5 block h-24 w-full rounded-2xl" />
      <span className="skeleton mt-4 block h-20 w-full rounded-2xl" />
    </section>
    <section className="panel p-5 sm:p-7"><span className="skeleton block h-4 w-24" /><span className="skeleton mt-3 block h-6 w-32" /><span className="skeleton mt-5 block h-24 w-full" /></section>
  </div>;
}
function CustomerOrdersSkeleton() {
  return <div role="status" className="space-y-3">
    <span className="sr-only">Loading your orders\u2026</span>
    {Array.from({ length: 3 }, (_, index) => <div key={index} className="rounded-2xl border border-slate-200 bg-white p-4 sm:p-5">
      <div className="flex flex-wrap justify-between gap-3">
        <div className="space-y-2"><span className="skeleton block h-3 w-20" /><span className="skeleton block h-5 w-40" /><span className="skeleton block h-3 w-24" /></div>
        <div className="flex gap-2"><span className="skeleton block h-6 w-16 rounded-full" /><span className="skeleton block h-6 w-20 rounded-full" /></div>
      </div>
      <span className="skeleton mt-4 block h-16 w-full rounded-xl" />
      <span className="skeleton mt-4 block h-3 w-full" />
    </div>)}
  </div>;
}
function ErrorMessage({ error, retry }) { return error ? <div role="alert" className="alert alert-error">{error}{retry && <button type="button" onClick={retry} className="font-semibold underline">Try again</button>}</div> : null; }
function StagePill({ stage }) { return <span className={`badge ${stageBadgeClass(stage)}`}>{stageName(stage)}</span>; }
function PaymentPill({ status }) { const paid = status === 'PAID'; const pending = status === 'PENDING'; return <span className={`badge ${paid ? 'badge-success' : pending ? 'badge-warning' : 'badge-danger'}`}>{paymentStatusLabel(status)}</span>; }

function CustomerStageProgress({ stage }) {
  const activeIndex = LAUNDRY_STAGES.indexOf(stage);
  const visual = stageVisual(stage);
  const shortLabels = ['Pending', 'Wash', 'Dry', 'Fold', 'Ready', 'Claimed'];
  return <ol aria-label={`Laundry progress: ${stageName(stage)}`} className="grid grid-cols-6 gap-1">
    {LAUNDRY_STAGES.map((value, index) => <li key={value} className="min-w-0 text-center" aria-current={index === activeIndex ? 'step' : undefined}>
      <span className={`block h-1.5 rounded-full ${activeIndex >= 0 && index <= activeIndex ? visual.bar : 'bg-slate-200'}`} />
      <span title={stageName(value)} className={`mt-1.5 block truncate text-[9px] font-medium sm:text-[10px] ${index === activeIndex ? `font-semibold ${visual.text}` : index < activeIndex ? 'text-slate-600' : 'text-slate-400'}`}>{shortLabels[index]}</span>
    </li>)}
  </ol>;
}

function CustomerOrderCard({ order, onPayWithPayPal, payingOrderId }) {
  const payEligible = isPayPalCheckoutEligible(order);
  const paying = payingOrderId === order.id;
  return <article className="rounded-2xl border border-slate-200 bg-white p-4 transition hover:border-brand-200 hover:shadow-soft sm:p-5">
    <Link to={`/customer/orders/${encodeURIComponent(order.id)}`} className="group block focus:outline-none">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0"><p className="text-xs font-bold uppercase tracking-wide text-slate-400">{order.orderCode}</p><h3 className="mt-1 truncate text-base font-semibold text-ink">{order.shopName || 'Laundry shop'}</h3><p className="mt-1 text-xs text-slate-500">{dateTime(order.createdAt)}</p></div>
        <div className="flex flex-wrap gap-2"><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></div>
      </div>
      <div className="mt-4 grid grid-cols-3 gap-3 rounded-xl bg-slate-50 p-3">
        <div className="min-w-0"><p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">Service</p><p className="mt-1 truncate text-sm font-medium text-ink">{order.serviceName || 'Laundry service'}</p></div>
        <div><p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">Quantity</p><div className="mt-1 text-sm font-medium text-ink"><OrderQuantityBadge order={order} /></div></div>
        <div><p className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">Total</p><p className="mt-1 text-sm font-semibold text-ink">{money(order.totalPrice)}</p></div>
      </div>
      <div className="mt-4"><div className="mb-2 flex items-center justify-between gap-2"><p className="text-xs font-semibold text-slate-600">Laundry progress</p><p className={`text-xs font-semibold ${stageVisual(order.stage).text}`}>{stageName(order.stage)}</p></div><CustomerStageProgress stage={order.stage} /></div>
    </Link>
    <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3">
      <div>
        {payEligible && (
          <button type="button" disabled={Boolean(payingOrderId)} onClick={() => onPayWithPayPal?.(order)} className="btn-primary btn-sm">
            {paying ? <LoaderCircle size={14} className="animate-spin" /> : <ExternalLink size={14} />}
            {paying ? 'Opening PayPal\u2026' : 'Pay with PayPal'}
          </button>
        )}
      </div>
      <Link to={`/customer/orders/${encodeURIComponent(order.id)}`} className="inline-flex items-center gap-1 text-xs font-semibold text-brand hover:text-brand-800">View order details <ArrowRight size={14} /></Link>
    </div>
  </article>;
}

export function OrdersListPage({ readOnly = false, embedded = false }) {
  const [stage, setStage] = useState(''); const [search, setSearch] = useState(''); const [page, setPage] = useState(0); const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [reload, setReload] = useState(0);
  const base = readOnly ? '/owner/orders' : '/staff/orders';
  useEffect(() => { let active = true; setLoading(true); setError('');
    api.get('/api/shops/orders', { params: { ...(stage ? { stage } : {}), ...(search.trim() ? { search: search.trim() } : {}), page } })
      .then(({ data }) => { if (active) setResult(normalizePagedRows(data)); }).catch((reason) => { if (active) setError(apiErrorMessage(reason)); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [stage, search, page, reload]);
  const rows = Array.isArray(result?.content) ? result.content : []; const total = result?.totalElements || 0; const pages = Math.max(1, result?.totalPages || 1);
  return <>
    {embedded ? <div className="mb-5 flex flex-wrap items-center justify-between gap-3"><p className="text-sm text-slate-500">Create and track orders for your shop.</p><button type="button" onClick={() => setReload((n) => n + 1)} disabled={loading} className="btn-secondary btn-sm"><RefreshCw size={16} className={loading ? 'animate-spin' : ''} />Refresh</button></div> : <Heading eyebrow={readOnly ? 'Owner workspace' : 'Staff workspace'} title="Orders" description={readOnly ? 'Orders for your shop. Owner access is read-only.' : 'Create and track orders for your shop.'} action={!readOnly && <Link to="/staff/new-order" className="btn-primary btn-md"><Plus size={17} />New order</Link>} />}
    <section className="mb-5 grid gap-3 rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:grid-cols-[minmax(0,1fr)_200px_auto] sm:p-5"><label className="block text-sm font-medium text-slate-700">Search by order code or customer<input type="search" value={search} onChange={(event) => { setSearch(event.target.value); setPage(0); }} placeholder="e.g. O-000123 or customer name" className="field-input mt-1.5" /></label><label className="block text-sm font-medium text-slate-700">Laundry stage<select value={stage} onChange={(event) => { setStage(event.target.value); setPage(0); }} className="field-input mt-1.5 bg-white"><option value="">All stages</option>{LAUNDRY_STAGES.map((value) => <option key={value} value={value}>{stageName(value)}</option>)}</select></label><div className="flex items-end">{(search || stage) && <button type="button" onClick={() => { setSearch(''); setStage(''); setPage(0); }} className="btn-secondary btn-md">Clear filters</button>}</div></section>
    <ErrorMessage error={error} retry={() => setReload((n) => n + 1)} />
    {loading ? <OrderListSkeleton /> : error ? null : !rows.length ? <div className="empty-state mt-5"><span className="empty-state-icon"><ClipboardList size={24} /></span><h2 className="card-title mt-4">No orders found</h2><p className="mx-auto mt-2 max-w-md text-sm leading-6 text-slate-500">{search || stage ? 'Try another search or stage filter.' : 'Orders created for this shop will appear here.'}</p><div className="mt-5 flex flex-wrap justify-center gap-2">{(search || stage) && <button type="button" onClick={() => { setSearch(''); setStage(''); setPage(0); }} className="btn-secondary btn-md">Clear filters</button>}{!readOnly && !embedded && <Link to="/staff/new-order" className="btn-primary btn-md">Create an order <ArrowRight size={16} /></Link>}</div></div> : <section className="mt-5 overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-soft"><div className="flex items-center justify-between border-b border-slate-100 px-5 py-4"><div><h2 className="font-semibold">Shop orders</h2><p className="mt-0.5 text-xs text-slate-500">{`${total} total \u00b7 newest first \u00b7 20 per page`}</p></div><span className="text-xs text-slate-500">Page {page + 1} of {pages}</span></div><div className="divide-y divide-slate-100">{rows.map((order) => <Link key={order.id} to={`${base}/${encodeURIComponent(order.id)}`} className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 hover:bg-slate-50"><div className="min-w-0"><p className="whitespace-nowrap font-semibold text-ink">{`${order.orderCode} · ${order.customerName}`}</p><div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-500"><span>{dateTime(order.createdAt)}</span><span>·</span><OrderQuantityBadge order={order} /><span>·</span><span>{order.serviceName}</span></div></div><div className="flex items-center gap-3"><div className="text-right"><div className="flex flex-wrap justify-end gap-2"><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></div><p className="mt-1 text-sm font-semibold text-ink">{money(order.totalPrice)}</p></div><ArrowRight size={17} className="text-slate-400" /></div></Link>)}</div><div className="flex items-center justify-between border-t border-slate-100 px-4 py-3"><p className="text-xs text-slate-500">Showing {rows.length} of {total}</p><div className="flex gap-2"><button type="button" disabled={page === 0} onClick={() => setPage((n) => Math.max(0, n - 1))} className="btn-secondary btn-sm">Previous</button><button type="button" disabled={page + 1 >= pages} onClick={() => setPage((n) => Math.min(pages - 1, n + 1))} className="btn-secondary btn-sm">Next</button></div></div></section>}
  </>;
}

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
  const capturePayPalPayment = async () => {
    setBusy(true);
    try {
      const { data } = await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/payments/paypal-capture`, {});
      setToast({ type: 'success', message: `PayPal Sandbox confirmed payment for ${data.orderCode}.` });
      setReload((n) => n + 1);
    } catch (reason) {
      throw new Error(apiErrorMessage(reason, 'PayPal payment could not be confirmed yet.'));
    } finally { setBusy(false); }
  };
  const cancelPaymentLink = async () => { setBusy(true); try { await api.post(`/api/shops/orders/${encodeURIComponent(orderId)}/payments/cancel-link`); setCancelLinkDialog(false); setToast({ type: 'success', message: `Pending online payment cancelled for ${order?.orderCode}.` }); setReload((n) => n + 1); } catch (reason) { throw new Error(apiErrorMessage(reason)); } finally { setBusy(false); } };
  return <><Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <Heading eyebrow={readOnly ? 'Owner workspace' : 'Staff workspace'} title={order?.orderCode || 'Order details'} description={readOnly ? 'Order details are read-only for owners.' : 'Review order preferences, payment status, and laundry progress.'} action={<Link to={base} className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-slate-200 px-3 text-sm font-semibold"><ArrowLeft size={16} />Orders</Link>} />
    <ErrorMessage error={error} retry={() => setReload((n) => n + 1)} />
    {loading ? <OrderDetailSkeleton /> : error ? null : !order ? <div className="rounded-2xl border border-dashed border-slate-200 bg-white p-10 text-center text-sm text-slate-500">Order not found.</div> : <div className="space-y-5">
        <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-7">
          <div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-wide text-slate-400">Customer</p><h2 className="mt-1 text-xl font-semibold text-ink">{order.customerName || 'Customer'}</h2><p className="mt-1 text-sm text-slate-500">{order.mobile || '\u2014'}</p></div><div className="flex flex-wrap gap-2"><StagePill stage={order.stage} /><PaymentPill status={order.paymentStatus} /></div></div>
          <div className="mt-5 grid gap-4 rounded-2xl bg-slate-50 p-4 sm:grid-cols-3"><div><p className="text-xs font-semibold uppercase text-slate-400">Service</p><p className="mt-1 font-semibold">{order.serviceName || '\u2014'}</p></div><div><p className="text-xs font-semibold uppercase text-slate-400">{weightLabel(order.unit)}</p><div className="mt-1 font-semibold"><OrderQuantityBadge order={order} /></div></div><div><p className="text-xs font-semibold uppercase text-slate-400">Total price</p><p className="mt-1 text-lg font-semibold">{money(order.totalPrice)}</p></div></div>
          <div className="mt-4 rounded-2xl border border-slate-100 p-4"><p className="text-xs font-semibold uppercase text-slate-400">Payment</p><p className="mt-1 text-sm font-medium">{paid ? `Paid by ${order.paymentMethod ? formatOrderPaymentMethod(order) : '\u2014'}` : pendingPayment ? (order?.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link pending' : 'PayPal payment pending (waiting for customer)') : 'Payment due'}</p><div className="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-xs text-slate-500"><span>Chosen method: {paymentMethodPreference === 'ONLINE' ? 'Online payment (PayPal)' : paymentMethodPreference === 'CASH' ? 'Cash' : 'Not specified (both available)'}</span><span>Timing: {paymentTiming === 'PAY_AT_CLAIM' ? 'Pay when claiming the laundry' : 'Pay now'}</span></div>
            {pendingPayment && <><p className="mt-2 text-xs text-slate-500">{order?.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link' : 'Share this link or QR code with the customer to pay'} {money(Number(order.paymentAmountCentavos || 0) / 100)}.</p>{order.paymentLinkUrl && order?.paymentMethod !== 'PAYMONGO' && <><div className="mt-2 flex flex-wrap items-center gap-3"><a className="inline-flex items-center gap-1 text-sm font-semibold text-brand underline" href={order.paymentLinkUrl} target="_blank" rel="noopener noreferrer">Customer PayPal link <ExternalLink size={14} /></a><button type="button" onClick={() => void copyPayPalLink(order.paymentLinkUrl)} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50">{copied ? <Check size={13} className="text-emerald-600" /> : <Copy size={13} />}{copied ? 'Copied' : 'Copy link'}</button></div><div className="mt-3 inline-flex rounded-xl border border-slate-100 bg-white p-3"><QRCodeSVG value={order.paymentLinkUrl} size={144} level="M" /></div></>}</>}
            {paid && <><p className="mt-2 text-xs text-slate-500">Paid {dateTime(order.paidAt)}</p>{order.paidByName && <p className="mt-1 text-xs text-slate-500">Recorded by {order.paidByName}</p>}</>}
          </div>
          {order.notes && <div className="mt-5 rounded-2xl bg-slate-50 p-4"><p className="text-xs font-semibold uppercase text-slate-400">Notes</p><p className="mt-1 whitespace-pre-wrap text-sm">{order.notes}</p></div>}
          <p className="mt-5 text-xs text-slate-400">Created {dateTime(order.createdAt)}</p>
        </section>
        <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft sm:p-7"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Order status</p><h2 className="mt-1 text-lg font-semibold">{stageName(order.stage)}</h2><div className="mt-5"><OrderStatusTracker stageHistory={detail?.history || []} currentStage={order.stage} showStaffName /></div>
          {readOnly ? <p className="mt-5 text-sm leading-6 text-slate-500">Owner order access is read-only.</p> : <div className="mt-6 flex flex-wrap gap-3">
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'ONLINE' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={sharePayPalLink} className="min-h-11 rounded-xl border border-sky-200 bg-sky-50 px-4 text-sm font-semibold text-sky-800 hover:bg-sky-100 disabled:opacity-50">{busy ? 'Generating link\u2026' : 'Share PayPal payment link'}</button>}
            {!paid && !pendingPayment && mayRecordPayment && (paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment</button>}
            {pendingPayment && <>{order?.paymentMethod !== 'PAYMONGO' && <button type="button" disabled={busy} onClick={() => { void capturePayPalPayment().catch((reason) => setToast({ type: 'error', message: reason.message })); }} className="min-h-11 rounded-xl border border-sky-200 bg-sky-50 px-4 text-sm font-semibold text-sky-800 hover:bg-sky-100 disabled:opacity-50">{busy ? 'Confirming\u2026' : 'Confirm PayPal payment'}</button>}<button type="button" disabled={busy} onClick={() => setCancelLinkDialog(true)} className="min-h-11 rounded-xl border border-red-200 bg-red-50 px-4 text-sm font-semibold text-red-800 disabled:opacity-50">Cancel pending payment</button>{(paymentMethodPreference === 'CASH' || paymentMethodPreference === null) && mayRecordPayment && <button type="button" disabled={busy} onClick={() => setCashDialog(true)} className="min-h-11 rounded-xl border border-emerald-200 bg-emerald-50 px-4 text-sm font-semibold text-emerald-800 hover:bg-emerald-100 disabled:opacity-50">Record cash payment instead</button>}</>}
            {nextStage ? <button type="button" disabled={busy || stageCooldown || (nextStage === 'CLAIMED' && !paid)} onClick={() => void advance()} className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:opacity-50">{busy && !stageCooldown ? <LoaderCircle size={16} className="animate-spin" /> : null}{nextStage === 'CLAIMED' && !paid ? 'Payment required before claim' : busy && !stageCooldown ? 'Saving…' : `Move to ${stageName(nextStage)}`}</button> : <p className="rounded-xl bg-emerald-50 p-3 text-sm text-emerald-800">This order has reached the final stage: Claimed.</p>}
          </div>}
        </section>
        {detail?.invoice && <InvoiceSection invoice={detail.invoice} order={order} />}
    </div>}
    {cancelLinkDialog && order && <ConfirmDialog title={`Cancel the pending online payment for ${order.orderCode}?`} message="The pending online payment will be cancelled and the order will return to Unpaid." confirmLabel="Cancel pending payment" cancelLabel="Keep pending" tone="danger" loading={busy} onConfirm={cancelPaymentLink} onCancel={() => setCancelLinkDialog(false)} formatError={apiErrorMessage} />}
    {cashDialog && order && <ConfirmDialog title="Record cash payment?" message={`Mark order ${order.orderCode} as paid in cash?${pendingPayment ? ' This will archive and supersede the pending online link.' : ''} This cannot be undone.`} confirmLabel="Record payment" cancelLabel="Cancel" tone="default" loading={busy} onConfirm={recordCashPayment} onCancel={() => setCashDialog(false)} formatError={apiErrorMessage} />}
  </>;
}
export function CustomerOrdersPage({ customerName = '' }) {
  const [result, setResult] = useState(null); const [page, setPage] = useState(0); const [loading, setLoading] = useState(true); const [error, setError] = useState(''); const [payError, setPayError] = useState(''); const [payingOrderId, setPayingOrderId] = useState(''); const [reload, setReload] = useState(0);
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
  const rows = Array.isArray(result?.content) ? result.content : []; const total = result?.totalElements ?? 0; const pages = Math.max(1, result?.totalPages || 1); const snapshot = customerOrderSnapshot(rows, total); const statsLoading = loading && result === null; const firstName = customerName.trim().split(/\s+/)[0] || 'there';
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
  return <div className="space-y-6">
    <section className="hero-gradient relative overflow-hidden rounded-[28px] px-6 py-7 text-white shadow-soft sm:px-9 sm:py-9">
      <div aria-hidden="true" className="absolute inset-0 bg-brand-950/30" />
      <div className="relative z-10 max-w-2xl"><p className="inline-flex items-center gap-2 rounded-full border border-white/20 bg-white/10 px-3 py-1.5 text-xs font-semibold text-white"><Droplets size={15} /> Customer workspace</p><h1 className="mt-4 text-3xl font-bold tracking-[-0.02em] sm:text-4xl">Welcome back, {firstName}.</h1><p className="mt-3 max-w-xl text-sm leading-6 text-slate-100 sm:text-base">{'Keep up with the laundry orders linked to your verified account\u2014stage, shop, and payment status in one place.'}</p><Link to="/track-order" className="mt-5 inline-flex min-h-11 items-center gap-2 rounded-xl bg-white px-4 text-sm font-semibold text-ink transition hover:bg-brand-50">Track a walk-in order <ExternalLink size={15} /></Link></div>
      <div aria-hidden="true" className="pointer-events-none absolute -right-10 -top-16 h-64 w-64 rounded-full border border-white/10 bg-white/5" /><div aria-hidden="true" className="pointer-events-none absolute -bottom-28 right-24 h-64 w-64 rounded-full border border-white/10" />
    </section>
    <section aria-label="Order overview" className="grid gap-3 sm:grid-cols-3">
      <article className="rounded-2xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><div className="flex items-center gap-3"><span className="grid h-10 w-10 place-items-center rounded-xl bg-brand-50 text-brand"><Package size={19} /></span><div><p className="text-xs font-medium text-slate-500">All linked orders</p><p className="mt-0.5 text-2xl font-semibold text-ink">{statsLoading ? <span className="skeleton inline-block h-7 w-12 align-bottom" aria-hidden="true" /> : snapshot.totalOrders}</p></div></div><p className="mt-3 text-xs text-slate-500">Across your verified customer account</p></article>
      <article className="rounded-2xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><div className="flex items-center gap-3"><span className="grid h-10 w-10 place-items-center rounded-xl bg-sky-50 text-sky-700"><Clock3 size={19} /></span><div><p className="text-xs font-medium text-slate-500">In progress</p><p className="mt-0.5 text-2xl font-semibold text-ink">{statsLoading ? <span className="skeleton inline-block h-7 w-12 align-bottom" aria-hidden="true" /> : snapshot.inProgressOnPage}</p></div></div><p className="mt-3 text-xs text-slate-500">On the currently loaded page</p></article>
      <article className="rounded-2xl border border-slate-100 bg-white p-4 shadow-soft sm:p-5"><div className="flex items-center gap-3"><span className="grid h-10 w-10 place-items-center rounded-xl bg-emerald-50 text-emerald-700"><BadgeCheck size={19} /></span><div><p className="text-xs font-medium text-slate-500">Ready for pickup</p><p className="mt-0.5 text-2xl font-semibold text-ink">{statsLoading ? <span className="skeleton inline-block h-7 w-12 align-bottom" aria-hidden="true" /> : snapshot.readyOnPage}</p></div></div><p className="mt-3 text-xs text-slate-500">On the currently loaded page</p></article>
    </section>
    <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1fr)_300px]">
      <section className="min-w-0 rounded-3xl border border-slate-100 bg-white p-4 shadow-soft sm:p-6">
        <div className="mb-5 flex flex-wrap items-start justify-between gap-3"><div><p className="page-eyebrow">Your laundry</p><h2 className="section-title mt-1">My orders</h2><p className="mt-1 text-sm text-slate-500">Orders linked to your verified account. Walk-in orders can be tracked separately.</p><p className="mt-1 text-xs text-slate-400">Auto-refreshes every 10 seconds while this tab is visible.</p></div><button type="button" disabled={loading} onClick={() => setReload((n) => n + 1)} className="btn-secondary btn-sm"><RefreshCw size={15} className={loading ? 'animate-spin' : ''} />Refresh</button></div>
        <ErrorMessage error={error || payError} retry={error ? () => setReload((n) => n + 1) : undefined} />
        {loading ? <CustomerOrdersSkeleton /> : error ? null : !rows.length ? <div className="empty-state"><span className="empty-state-icon"><ClipboardList size={25} /></span><h3 className="card-title mt-4">No linked orders yet</h3><p className="mx-auto mt-2 max-w-md text-sm leading-6 text-slate-600">When you place an order, ask the shop to attach it using the exact email on your verified SpindleTrack account. It will appear here once linked.</p><Link to="/track-order" className="btn-primary btn-sm mt-5">Track a walk-in order <ArrowRight size={15} /></Link></div> : <>
          <div aria-live="polite" className="space-y-3">{rows.map((order) => <CustomerOrderCard key={order.id} order={order} onPayWithPayPal={payWithPayPal} payingOrderId={payingOrderId} />)}</div>
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4"><p className="text-xs text-slate-500">{`${total} linked order${total === 1 ? '' : 's'} \u00b7 page ${page + 1} of ${pages}`}</p><div className="flex gap-2"><button type="button" disabled={page === 0 || loading} onClick={() => setPage((n) => Math.max(0, n - 1))} className="btn-secondary btn-sm">Previous</button><button type="button" disabled={page + 1 >= pages || loading} onClick={() => setPage((n) => Math.min(pages - 1, n + 1))} className="btn-secondary btn-sm">Next</button></div></div>
        </>}
      </section>
      <aside className="space-y-4">
        <section className="rounded-3xl border border-slate-100 bg-white p-5 shadow-soft"><p className="text-xs font-bold uppercase tracking-[.16em] text-brand">Quick links</p><Link to="/track-order" className="mt-4 flex items-start gap-3 rounded-2xl border border-slate-100 p-3 transition hover:border-brand-200 hover:bg-brand-50/50"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-brand-50 text-brand"><Search size={17} /></span><span><span className="block text-sm font-semibold text-ink">Track a walk-in order</span><span className="mt-1 block text-xs leading-5 text-slate-500">Use the order code and mobile number given to the shop.</span></span></Link><Link to="/register-shop" className="mt-3 flex items-start gap-3 rounded-2xl border border-slate-100 p-3 transition hover:border-brand-200 hover:bg-brand-50/50"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-slate-100 text-slate-700"><Store size={17} /></span><span><span className="block text-sm font-semibold text-ink">Register your shop</span><span className="mt-1 block text-xs leading-5 text-slate-500">Own a laundry business? Submit it for review.</span></span></Link></section>
        <section className="rounded-3xl border border-brand-100 bg-brand-50/70 p-5"><div className="flex items-center gap-2 text-sm font-semibold text-brand-950"><BadgeCheck size={17} /> Why an order may be missing</div><p className="mt-2 text-sm leading-6 text-brand-900/80">Account orders appear after shop staff link them to your exact verified email. Walk-in lookup is separate and asks for your order code and mobile number.</p></section>
      </aside>
    </div>
  </div>;
}
