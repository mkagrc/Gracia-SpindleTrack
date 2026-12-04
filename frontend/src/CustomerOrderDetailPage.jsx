import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, ExternalLink, LoaderCircle, Receipt, RefreshCw } from 'lucide-react';
import api, { apiErrorMessage } from './api.js';
import { formatDateTime, formatOrderPaymentMethod, formatPaymentMethod, formatPaymentStatus, formatPeso } from './formatters.js';
import { isPayPalCheckoutEligible, normalizeOrderDetailResponse } from './orderPageData.js';
import { savePendingPayPalOrder } from './paypalSession.js';
import Toast from './Toast.jsx';
import usePaymentSync from './usePaymentSync.js';
import OrderStatusTracker, { stageDisplayLabel } from './components/OrderStatusTracker.jsx';
import OrderQuantityBadge from './components/OrderQuantityBadge.jsx';
import InvoiceSection from './InvoiceSection.jsx';
import { Card, PageHeader, StatusChip } from './components/BentoUI.jsx';

function createClientRequestId(cryptoSource = globalThis.crypto) {
  if (cryptoSource?.randomUUID) return cryptoSource.randomUUID();
  if (!cryptoSource?.getRandomValues) throw new Error('Secure UUID generation is unavailable.');
  const bytes = cryptoSource.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export default function CustomerOrderDetailPage() {
  const { orderId } = useParams();
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [payBusy, setPayBusy] = useState(false);
  const [payError, setPayError] = useState('');
  const [reload, setReload] = useState(0);
  const [toast, setToast] = useState(null);
  const requestIdRef = useRef('');
  const pollingStoppedRef = useRef(false);

  useEffect(() => {
    let active = true;
    pollingStoppedRef.current = false;
    const fetchOrder = (showLoading) => {
      if (pollingStoppedRef.current) return Promise.resolve();
      if (showLoading) setLoading(true);
      setError('');
      return api.get(`/api/me/orders/${encodeURIComponent(orderId)}`)
        .then(({ data }) => { if (active) { const nextDetail = normalizeOrderDetailResponse(data); setDetail(nextDetail); if (nextDetail.order?.stage === 'CLAIMED') pollingStoppedRef.current = true; } })
        .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
        .finally(() => { if (active && showLoading) setLoading(false); });
    };
    void fetchOrder(true);
    const refreshVisible = () => { if (typeof document === 'undefined' || document.visibilityState !== 'visible') return; void fetchOrder(false); };
    const timer = window.setInterval(refreshVisible, 10_000);
    document.addEventListener('visibilitychange', refreshVisible);
    return () => { active = false; window.clearInterval(timer); document.removeEventListener('visibilitychange', refreshVisible); };
  }, [orderId, reload]);

  const order = detail?.order;
  const paid = order?.paymentStatus === 'PAID';
  const payEligible = isPayPalCheckoutEligible(order);
  const payAtClaimWaiting = !paid && order?.paymentMethodPreference === 'ONLINE'
    && order?.paymentTiming === 'PAY_AT_CLAIM' && order?.stage !== 'READY' && order?.stage !== 'CLAIMED';

  const { syncExpired, refreshPaymentSync } = usePaymentSync({
    orders: order ? [order] : [],
    syncUrl: () => `/api/me/orders/${encodeURIComponent(orderId)}/payments/paypal-sync`,
    onPaid: () => {
      setDetail((current) => current?.order ? { ...current, order: { ...current.order, paymentStatus: 'PAID', paymentMethod: 'PAYPAL' } } : current);
      setToast({ type: 'success', message: 'Payment received.' });
      setReload((value) => value + 1);
    },
  });

  const payWithPayPal = async () => {
    setPayBusy(true);
    setPayError('');
    try {
      if (!requestIdRef.current) requestIdRef.current = createClientRequestId();
      const { data } = await api.post(`/api/me/orders/${encodeURIComponent(orderId)}/payments/paypal-order`, {
        clientRequestId: requestIdRef.current,
      });
      const approvalUrl = data.approvalUrl || data.paymentLinkUrl;
      const paypalOrderId = data.paypalOrderId || data.paymentLinkId;
      const storage = typeof window !== 'undefined' ? window.sessionStorage : null;
      savePendingPayPalOrder(storage, {
        flow: 'customer',
        orderId,
        orderCode: data.order?.orderCode || order?.orderCode || '',
        paypalOrderId,
      });
      if (approvalUrl && typeof window !== 'undefined') {
        window.location.assign(approvalUrl);
        return;
      }
      setPayError('PayPal checkout link is unavailable. Please try again.');
    } catch (reason) {
      requestIdRef.current = '';
      setPayError(apiErrorMessage(reason, 'PayPal checkout could not be started.'));
    } finally {
      setPayBusy(false);
    }
  };

  const paymentTone = paid ? 'success' : order?.paymentStatus === 'PENDING' ? 'info' : 'warning';

  return (
    <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <div className="space-y-5">
      <PageHeader
        eyebrow="Customer"
        title={order?.orderCode || 'Order details'}
        description={order?.shopName ? `Laundry order at ${order.shopName}.` : 'Private details for your linked order.'}
        action={<div className="flex flex-wrap items-center gap-2">
          {order && <StatusChip tone="brand">{stageDisplayLabel(order.stage || 'RECEIVED')}</StatusChip>}
          {order && <StatusChip tone={paymentTone}>{formatPaymentStatus(order.paymentStatus)}</StatusChip>}
          <Link to="/customer/orders" className="btn-secondary min-h-10 px-3 text-sm">
            <ArrowLeft size={16} />My orders
          </Link>
        </div>}
      />

      {error && (
        <div role="alert" className="flex flex-wrap justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
          <span>{error}</span>
          <button type="button" onClick={() => setReload((value) => value + 1)} className="font-semibold underline">Try again</button>
        </div>
      )}

      {loading && !order ? (
        <div role="status" className="flex min-h-48 items-center justify-center gap-3 text-sm text-slate-500">
          <LoaderCircle size={20} className="animate-spin text-brand" />Loading your order{'\u2026'}
        </div>
      ) : order ? (
        <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_360px]">
          <section className="space-y-5">
            <Card>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <p className="text-xs font-bold uppercase tracking-wide text-slate-400">{order.shopName || 'Laundry shop'}</p>
                  <h2 className="mt-1 text-xl font-semibold text-ink">{order.serviceName || 'Laundry service'}</h2>
                  <p className="mt-1.5 text-sm text-slate-500">Created {formatDateTime(order.createdAt)}</p>
                </div>
              </div>
              <dl className="mt-5 grid gap-4 rounded-2xl bg-slate-50 p-4 sm:grid-cols-3">
                <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Service</dt><dd className="mt-1 text-sm font-semibold text-ink">{order.serviceName || 'Laundry service'}</dd></div>
                <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Quantity</dt><dd className="mt-1 text-sm font-semibold text-ink"><OrderQuantityBadge order={order} /></dd></div>
                <div><dt className="text-xs font-semibold uppercase tracking-wide text-slate-400">Total</dt><dd className="mt-1 text-2xl font-semibold text-ink">{formatPeso(detail.invoice?.total ?? order.totalPrice)}</dd></div>
              </dl>
              {order.paymentMethod && (
                <p className="mt-3 text-sm text-slate-500">
                  Payment method: {formatOrderPaymentMethod(order)}
                  {order.paidAt ? ` \u00b7 ${formatDateTime(order.paidAt)}` : ''}
                </p>
              )}
            </Card>

            {detail.invoice ? (
              <InvoiceSection invoice={detail.invoice} order={order} customerView />
            ) : (
              <Card title="Invoice">
                <div className="flex items-start gap-3">
                  <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-amber-50 text-amber-700">
                    <Receipt size={18} />
                  </span>
                  <p className="text-sm leading-6 text-slate-600">
                    Your invoice will be available once your payment is recorded.
                  </p>
                </div>
              </Card>
            )}

            <Card
              title="Order status"
              action={<button
                type="button"
                disabled={loading}
                onClick={() => setReload((value) => value + 1)}
                className="btn-secondary min-h-9 px-3 text-xs"
              >
                <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />Refresh status
              </button>}
            >
              <OrderStatusTracker stageHistory={detail.history || []} currentStage={order.stage} showStaffName={false} />
            </Card>

            <Card title="Payment history">
              {!(detail.paymentHistory || []).length ? (
                <p className="text-sm text-slate-500">No payment events are available yet.</p>
              ) : (
                <ol className="divide-y divide-line/70">
                  {detail.paymentHistory.map((event, index) => (
                    <li key={`${event.status}-${event.occurredAt || index}`} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <div>
                        <p className="text-sm font-semibold text-ink">{formatPaymentStatus(event.status)}</p>
                        {event.method && <p className="mt-0.5 text-xs text-slate-500">{formatPaymentMethod(event.method)}</p>}
                      </div>
                      <time className="text-xs text-slate-500">{formatDateTime(event.occurredAt)}</time>
                    </li>
                  ))}
                </ol>
              )}
            </Card>
          </section>

          <Card className="h-fit" title="Payment">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-lg font-semibold text-ink">{formatPaymentStatus(order.paymentStatus)}</p>
              <StatusChip tone={paymentTone}>{order.paymentStatus === 'PAID' ? 'Paid' : order.paymentStatus === 'PENDING' ? 'Pending online' : 'Unpaid'}</StatusChip>
            </div>
            {paid && order.paidAt && (
              <p className="mt-1 text-xs text-slate-500">Paid {formatDateTime(order.paidAt)}</p>
            )}
            {payError && (
              <p role="alert" className="mt-3 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">
                {payError}
              </p>
            )}
            {payEligible && (
              <button
                type="button"
                disabled={payBusy}
                onClick={() => void payWithPayPal()}
                className="btn-accent mt-4 min-h-11 w-full"
              >
                {payBusy ? <LoaderCircle size={16} className="animate-spin" /> : <ExternalLink size={16} />}
                {payBusy ? 'Opening PayPal…' : 'Pay with PayPal'}
              </button>
            )}
            {payAtClaimWaiting && (
              <p className="mt-3 rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-600">
                Online payment (PayPal) will be available once your order is Ready for pickup.
              </p>
            )}
            {order.paymentStatus === 'PENDING' && order.paymentMethod !== 'PAYMONGO' && (
              <p className="mt-3 rounded-xl bg-slate-50 p-3 text-xs leading-5 text-slate-600">
                This order updates to Paid automatically once your PayPal payment is completed.
              </p>
            )}
            {syncExpired && (
              <button
                type="button"
                onClick={refreshPaymentSync}
                className="mt-2 inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <RefreshCw size={13} />Refresh payment status
              </button>
            )}
            <p className="mt-3 text-sm leading-6 text-slate-500">
              For updates about this order, contact {order.shopName || 'the laundry shop'} directly.
            </p>
          </Card>
        </div>
      ) : !loading && (
        <div className="rounded-2xl border border-dashed border-slate-200 bg-white p-10 text-center text-sm text-slate-500">
          Order not found.
        </div>
      )}
    </div>
    </>
  );
}
