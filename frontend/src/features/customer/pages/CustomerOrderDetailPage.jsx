import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Banknote, ExternalLink, LoaderCircle, Pencil, Receipt, RefreshCw, Star, Wallet } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { formatDateTime, formatOrderPaymentMethod, formatPaidAt, formatPaymentStatus, formatPeso, formatSavedPaymentMethod } from '@shared/utils/formatters.js';
import { isPayPalCheckoutEligible, normalizeOrderDetailResponse } from '@shared/utils/orderPageData.js';
import { savePendingPayPalOrder } from '@features/payment/paypal/paypalSession.js';
import Toast from '@shared/components/Toast.jsx';
import usePaymentSync from '@features/payment/services/usePaymentSync.js';
import { stageDisplayLabel } from '@shared/OrderStepper/OrderStatusTracker.jsx';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import InvoiceSection from '@shared/components/InvoiceSection.jsx';
import { Card, CountUp } from '@shared/components/BentoUI.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import { formatKgValue, normalizeBillingType } from '@shared/utils/orderPricing.js';

function createClientRequestId(cryptoSource = globalThis.crypto) {
  if (cryptoSource?.randomUUID) return cryptoSource.randomUUID();
  if (!cryptoSource?.getRandomValues) throw new Error('Secure UUID generation is unavailable.');
  const bytes = cryptoSource.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

const RATING_WORDS = ['Select stars', 'Poor', 'Fair', 'Good', 'Very good', 'Excellent'];

function StarRow({ value, size = 16 }) {
  return (
    <span className="inline-flex items-center gap-0.5 text-amber-500" aria-hidden="true">
      {[1, 2, 3, 4, 5].map((index) => (
        <Star key={index} size={size} fill={index <= value ? 'currentColor' : 'none'} strokeWidth={1.8} />
      ))}
    </span>
  );
}

function StarsInput({ value, hover, onChange, onHover }) {
  return (
    <div role="radiogroup" aria-label="Star rating" className="inline-flex items-center gap-2">
      {[1, 2, 3, 4, 5].map((index) => {
        const active = index <= (hover || value);
        return (
          <button
            key={index}
            type="button"
            role="radio"
            aria-checked={value === index}
            aria-label={`${index} star${index > 1 ? 's' : ''}`}
            onMouseEnter={() => onHover(index)}
            onMouseLeave={() => onHover(0)}
            onFocus={() => onHover(index)}
            onBlur={() => onHover(0)}
            onClick={() => onChange(index)}
            className={`rating-star ${active ? 'is-active' : ''} ${value === index ? 'rating-star-pop' : ''}`}
          >
            <Star size={26} fill={active ? 'currentColor' : 'none'} strokeWidth={1.8} aria-hidden="true" />
          </button>
        );
      })}
    </div>
  );
}

function RatingCard({ orderId, shopName, onToast }) {
  const [rating, setRating] = useState(null);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState(false);
  const [stars, setStars] = useState(0);
  const [hover, setHover] = useState(0);
  const [comment, setComment] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    api.get(`/api/me/orders/${encodeURIComponent(orderId)}/rating`)
      .then(({ data }) => {
        if (active) setRating(data && typeof data === 'object' && data.stars ? data : null);
      })
      .catch(() => { if (active) setRating(null); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [orderId]);

  const startEdit = () => {
    setStars(rating?.stars || 0);
    setComment(rating?.comment || '');
    setError('');
    setEditing(true);
  };

  const submit = async (event) => {
    event.preventDefault();
    if (!stars) { setError('Choose a star rating first.'); return; }
    setBusy(true); setError('');
    try {
      const { data } = await api.put(`/api/me/orders/${encodeURIComponent(orderId)}/rating`, {
        stars,
        comment: comment.trim() || null,
      });
      setRating(data || { stars, comment: comment.trim() || null });
      setEditing(false);
      setHover(0);
      onToast({ type: 'success', message: 'Thanks for rating this shop!' });
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Your rating could not be saved.'));
    } finally {
      setBusy(false);
    }
  };

  if (loading) return null;

  return (
    <Card className="order-detail-enter order-detail-rating">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0">
          <p className="text-[11px] font-bold uppercase tracking-[0.14em] text-cyan-800">Your rating</p>
          <h2 className="mt-1 text-xl font-bold leading-snug tracking-tight text-ink">Rate {shopName || 'this shop'}</h2>
        </div>
        {rating && !editing && <StarRow value={rating.stars} />}
      </div>

      {rating && !editing ? (
        <div className="mt-3">
          <p className="flex flex-wrap items-center gap-2 text-sm font-semibold text-ink">
            Thanks! You rated <StarRow value={rating.stars} /><span className="sr-only">{rating.stars} out of 5 stars</span>
          </p>
          {rating.comment && <p className="mt-2 rounded-xl bg-[#F8FBFD] p-3 text-sm leading-6 text-slate-600">{rating.comment}</p>}
          <button type="button" onClick={startEdit} className="mt-3 inline-flex items-center gap-1.5 text-sm font-semibold text-cyan-800 hover:text-cyan-900">
            <Pencil size={14} aria-hidden="true" />Edit rating
          </button>
        </div>
      ) : (
        <form onSubmit={submit} className="mt-2">
          <p className="text-[13px] leading-5 text-slate-500">How was your experience at {shopName || 'this shop'}? Your rating helps other customers choose.</p>
          <div className="mt-2 flex flex-wrap items-center gap-3">
            <StarsInput value={stars} hover={hover} onChange={setStars} onHover={setHover} />
            <span className="text-xs font-semibold text-slate-500" aria-live="polite">{RATING_WORDS[hover || stars]}</span>
          </div>
          <label className="mt-3 block text-sm font-medium text-slate-700" htmlFor="rating-comment">
            Comment <span className="font-normal text-slate-400">(optional)</span>
            <textarea
              id="rating-comment"
              rows={3}
              maxLength={300}
              value={comment}
              onChange={(event) => setComment(event.target.value)}
              className="field-textarea mt-1.5 resize-y"
              placeholder="Share what stood out about your laundry experience"
            />
          </label>
          <p className="mt-1 text-right text-[11px] text-slate-400">{comment.length}/300</p>
          {error && <p role="alert" className="mt-2 rounded-xl bg-rose-50 p-3 text-sm text-rose-800">{error}</p>}
          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button type="submit" disabled={busy || !stars} className="inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl bg-[#0A1F3C] px-5 text-sm font-semibold text-white transition hover:bg-[#123A6B] disabled:cursor-not-allowed disabled:opacity-50">
              {busy ? <><LoaderCircle size={16} className="animate-spin" aria-hidden="true" />Saving…</> : rating ? 'Update rating' : 'Submit rating'}
            </button>
            {rating && <button type="button" onClick={() => { setEditing(false); setError(''); setHover(0); }} className="btn-secondary min-h-11 px-4 text-sm">Cancel</button>}
          </div>
          <p className="mt-2.5 text-[11.5px] leading-4 text-slate-400">One rating per order. You can update it anytime.</p>
        </form>
      )}
    </Card>
  );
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
        .then(({ data }) => {
          if (!active) return;
          const nextDetail = normalizeOrderDetailResponse(data);
          setDetail(nextDetail);
          if (nextDetail.order?.stage === 'CLAIMED' || nextDetail.order?.stage === 'CANCELLED') pollingStoppedRef.current = true;
        })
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
  const savedMethod = formatSavedPaymentMethod(order?.paymentMethod
    || (order?.paymentMethodPreference === 'CASH' ? 'CASH' : order?.paymentMethodPreference === 'ONLINE' ? 'PAYPAL' : null));
  const MethodIcon = savedMethod === 'Cash' ? Banknote : Wallet;
  const methodLine = paid
    ? `Paid via ${savedMethod || formatOrderPaymentMethod(order)}`
    : savedMethod ? `Payment method: ${savedMethod}` : 'Payment method: Not yet paid';
  const payEligible = isPayPalCheckoutEligible(order);
  const invoiceService = detail?.invoice?.service || {};
  const billingType = normalizeBillingType({ billingType: invoiceService.billingType || order?.billingType || order?.quantityUnit || order?.unit });
  const capacityText = billingType === 'PER_LOAD' && Number(invoiceService.capacityKg) > 0
    ? `Fits about ${formatKgValue(invoiceService.capacityKg)} kg per load`
    : '';
  const minimumText = billingType === 'PER_KG' && Number(invoiceService.minimumKg) > 0
    ? `Minimum ${formatKgValue(invoiceService.minimumKg)} kg`
    : '';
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

  return (
    <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <div className="space-y-5">
      <section className="order-hero">
        <span aria-hidden="true" className="directory-orb directory-orb-1" />
        <span aria-hidden="true" className="directory-orb directory-orb-2" />
        <Link to="/customer/orders" className="glass-pill inline-flex min-h-9 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold text-white">
          <ArrowLeft size={14} aria-hidden="true" />My orders
        </Link>
        <div className="relative mt-4 flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
          <div className="min-w-0">
            <p className="text-[10.5px] font-bold uppercase tracking-[0.18em] text-cyan-200">Customer · Order</p>
            <h1 className="mt-1.5 break-words text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl lg:text-[42px]">{order?.orderCode || 'Order details'}</h1>
            <p className="mt-2 text-sm leading-6 text-white/70">
              {order?.shopName ? `Laundry order at ${order.shopName}` : 'Private details for your linked order.'}
              {order?.createdAt ? ` · Created ${formatDateTime(order.createdAt)}` : ''}
            </p>
          </div>
          {order && (
            <div className="flex flex-wrap items-center gap-2">
              <span className="order-hero-pill is-stage">{stageDisplayLabel(order.stage || 'RECEIVED')}</span>
              <span className={`order-hero-pill ${paid ? 'is-paid' : 'is-unpaid'}`}>{formatPaymentStatus(order.paymentStatus)}</span>
            </div>
          )}
        </div>
      </section>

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
        <>
          <Card
            title="Order status"
            className="order-detail-enter"
            action={<button
              type="button"
              disabled={loading}
              onClick={() => setReload((value) => value + 1)}
              className="btn-secondary min-h-9 px-3 text-xs"
            >
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />Refresh status
            </button>}
          >
            <OrderStepper status={order.stage} variant="detail" stageHistory={detail.history || []} showStaffName={false} />
          </Card>

          <div className="order-detail-grid">
            <section className="order-detail-main space-y-5">
              {detail.invoice ? (
                <InvoiceSection invoice={detail.invoice} order={order} customerView />
              ) : (
                <Card title="Invoice">
                  <div className="rounded-2xl border border-dashed border-slate-200 bg-slate-50/50 px-5 py-8 text-center">
                    <span className="mx-auto grid h-11 w-11 place-items-center rounded-2xl bg-white text-slate-400 shadow-sm">
                      <Receipt size={19} aria-hidden="true" />
                    </span>
                    <p className="mt-3 text-sm font-semibold text-slate-600">Invoice will appear here once available</p>
                    <p className="mt-1 text-xs text-slate-500">It is generated after your payment is recorded.</p>
                  </div>
                </Card>
              )}
            </section>

            <div className="order-detail-side">
              <section className="payment-card order-detail-enter">
                <div className="flex items-center justify-between gap-2">
                  <h2 className="text-sm font-bold text-white">Payment</h2>
                  <span className={`order-hero-pill ${paid ? 'is-paid' : 'is-unpaid'}`}>{paid ? 'Paid' : order.paymentStatus === 'PENDING' ? 'Pending online' : 'Unpaid'}</span>
                </div>
                <p className="mt-5 text-[11px] font-semibold uppercase tracking-[0.14em] text-cyan-200">Amount due</p>
                <p className="order-detail-amount mt-1 text-4xl font-extrabold leading-tight tabular-nums text-white">
                  <CountUp value={Number(detail.invoice?.total ?? order.totalPrice ?? 0)} format={(value) => formatPeso(value)} />
                </p>
                <p className="mt-2 flex items-center gap-1.5 text-xs font-medium text-white/75">
                  <MethodIcon size={14} aria-hidden="true" />
                  {methodLine}
                </p>
                {paid && order.paidAt && <p className="mt-1 text-xs text-white/60">Paid {formatPaidAt(order.paidAt)}</p>}
                {payError && (
                  <p role="alert" className="mt-3 rounded-xl border border-rose-300/40 bg-rose-500/15 px-3 py-2 text-xs text-rose-100">
                    {payError}
                  </p>
                )}
                {payEligible && (
                  <button
                    type="button"
                    disabled={payBusy}
                    onClick={() => void payWithPayPal()}
                    className="mt-4 inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-full bg-white px-4 text-sm font-semibold text-[#0A1F3C] shadow-sm transition hover:bg-white/90 disabled:opacity-60"
                  >
                    {payBusy ? <LoaderCircle size={16} className="animate-spin" /> : <ExternalLink size={16} />}
                    {payBusy ? 'Opening PayPal…' : 'Pay with PayPal'}
                  </button>
                )}
                {payAtClaimWaiting && (
                  <p className="mt-3 rounded-xl bg-white/10 p-3 text-xs leading-5 text-white/75">
                    Online payment (PayPal) will be available once your order is Ready for pickup.
                  </p>
                )}
                {order.paymentStatus === 'PENDING' && order.paymentMethod !== 'PAYMONGO' && (
                  <p className="mt-3 rounded-xl bg-white/10 p-3 text-xs leading-5 text-white/75">
                    This order updates to Paid automatically once your PayPal payment is completed.
                  </p>
                )}
                {syncExpired && (
                  <button
                    type="button"
                    onClick={refreshPaymentSync}
                    className="mt-3 inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-white/25 px-2.5 text-xs font-semibold text-white/85 hover:bg-white/10"
                  >
                    <RefreshCw size={13} />Refresh payment status
                  </button>
                )}
                <p className="mt-4 text-xs leading-5 text-white/55">
                  For updates about this order, contact {order.shopName || 'the laundry shop'} directly.
                </p>
              </section>

              <Card className="order-detail-enter order-detail-package">
                <div className="flex items-center gap-3">
                  <ShopAvatar src={order.shopImageUrl} name={order.shopName || 'Laundry shop'} size={40} />
                  <div className="min-w-0">
                    <p className="truncate text-[11px] font-bold uppercase tracking-[0.14em] text-slate-400">{order.shopName || 'Laundry shop'}</p>
                    <h2 className="mt-1.5 text-xl font-bold leading-snug tracking-tight text-ink">{order.serviceName || 'Laundry service'}</h2>
                  </div>
                </div>
                <dl className="mt-4 divide-y divide-line/70 border-y border-line/70">
                  <div className="flex items-center justify-between gap-4 py-3">
                    <dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Service</dt>
                    <dd className="min-w-0 max-w-[65%] text-right text-sm font-semibold text-ink [overflow-wrap:anywhere]">{order.serviceName || 'Laundry service'}</dd>
                  </div>
                  <div className="flex items-center justify-between gap-4 py-3">
                    <dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">Quantity</dt>
                    <dd className="flex min-w-0 max-w-[65%] justify-end text-right text-sm font-semibold text-ink">
                      <OrderQuantityBadge order={order} className="justify-end gap-2" />
                    </dd>
                  </div>
                  {(capacityText || minimumText) && (
                    <div className="flex items-center justify-between gap-4 py-3">
                      <dt className="text-[11px] font-bold uppercase tracking-[0.1em] text-slate-400">{capacityText ? 'Capacity' : 'Minimum'}</dt>
                      <dd className="min-w-0 max-w-[65%] text-right text-sm text-slate-600">{capacityText || minimumText}</dd>
                    </div>
                  )}
                </dl>
                {order.paymentMethod && (
                  <p className="pt-3 text-xs leading-5 text-slate-500 [overflow-wrap:anywhere]">
                    Payment method: {formatOrderPaymentMethod(order)}
                    {order.paidAt ? ` · ${formatPaidAt(order.paidAt)}` : ''}
                  </p>
                )}
              </Card>

              {order.stage === 'CLAIMED' && (
                <RatingCard orderId={orderId} shopName={order.shopName} onToast={setToast} />
              )}
            </div>
          </div>
        </>
      ) : !loading && (
        <div className="rounded-2xl border border-dashed border-slate-200 bg-white p-10 text-center text-sm text-slate-500">
          Order not found.
        </div>
      )}
    </div>
    </>
  );
}
