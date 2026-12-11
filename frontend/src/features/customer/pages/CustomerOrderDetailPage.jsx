import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, ExternalLink, LoaderCircle, Pencil, Receipt, RefreshCw, Star } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { formatDateTime } from '@shared/utils/formatters.js';
import { isPayPalCheckoutEligible, normalizeOrderDetailResponse } from '@shared/utils/orderPageData.js';
import { savePendingPayPalOrder } from '@features/payment/paypal/paypalSession.js';
import { sharedPayPalLinkUrl, startPayPalPayment } from '@features/payment/paypal/paymentLink.js';
import Toast from '@shared/components/Toast.jsx';
import usePaymentSync from '@features/payment/services/usePaymentSync.js';
import useLiveOrderStatus from '@shared/hooks/useLiveOrderStatus.js';
import { liveStageOrApi } from '@shared/services/orderStatusRealtime.js';
import { Card } from '@shared/components/BentoUI.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import OrderDetailCard, { OrderDetailInvoiceCard } from '@shared/components/OrderDetailCard.jsx';
import { useAuth } from '@shared/services/AuthContext.jsx';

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

function RatingCard({ orderId, shopName, onToast, embedded = false }) {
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

  const body = (
    <>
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
    </>
  );

  if (embedded) {
    return <section aria-label="Your rating" className="order-detail-rating mt-4 border-t border-line/70 pt-4">{body}</section>;
  }
  return <Card className="order-detail-enter order-detail-rating">{body}</Card>;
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
  const refreshRef = useRef(() => {});
  const { session } = useAuth();
  const [profile, setProfile] = useState(null);

  useEffect(() => {
    let active = true;
    api.get('/api/me/profile')
      .then(({ data }) => { if (active) setProfile(data && typeof data === 'object' ? data : null); })
      .catch(() => { /* The order still renders with the session name. */ });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    let active = true;
    const fetchOrder = (showLoading) => {
      if (showLoading) setLoading(true);
      setError('');
      return api.get(`/api/me/orders/${encodeURIComponent(orderId)}`)
        .then(({ data }) => {
          if (!active) return;
          setDetail(normalizeOrderDetailResponse(data));
        })
        .catch((reason) => { if (active) setError(apiErrorMessage(reason)); })
        .finally(() => { if (active && showLoading) setLoading(false); });
    };
    refreshRef.current = () => fetchOrder(false);
    void fetchOrder(true);
    return () => { active = false; refreshRef.current = () => {}; };
  }, [orderId, reload]);

  const apiOrder = detail?.order;
  const liveStages = useLiveOrderStatus(apiOrder ? [apiOrder.id] : [], {
    enabled: Boolean(apiOrder && apiOrder.stage !== 'CLAIMED' && apiOrder.stage !== 'CANCELLED'),
    onChange: () => { void refreshRef.current(); },
  });
  const liveStage = liveStageOrApi(apiOrder, liveStages);
  const order = liveStage && apiOrder && liveStage !== apiOrder.stage ? { ...apiOrder, stage: liveStage } : apiOrder;
  const paid = order?.paymentStatus === 'PAID';
  const sharedLink = sharedPayPalLinkUrl(order);
  const payEligible = !sharedLink && isPayPalCheckoutEligible(order);
  const payAtClaimWaiting = !paid && order?.paymentMethodPreference === 'ONLINE'
    && order?.paymentTiming === 'PAY_AT_CLAIM' && order?.stage !== 'READY' && order?.stage !== 'CLAIMED';
  const customerName = profile?.fullName || session?.fullName || '';
  const customerMobile = profile?.mobileNumber || '';
  const headerSubtitle = order?.shopName
    ? `Laundry order at ${order.shopName}${order.createdAt ? ` · Created ${formatDateTime(order.createdAt)}` : ''}`
    : order?.createdAt ? `Created ${formatDateTime(order.createdAt)}` : '';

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
      const result = await startPayPalPayment({
        order,
        createOrder: async () => {
          if (!requestIdRef.current) requestIdRef.current = createClientRequestId();
          const { data } = await api.post(`/api/me/orders/${encodeURIComponent(orderId)}/payments/paypal-order`, {
            clientRequestId: requestIdRef.current,
          });
          return data;
        },
      });
      if (result.mode !== 'create') return;
      const data = result.data;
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
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link to="/customer/orders" className="btn-secondary min-h-10 px-3 text-sm">
          <ArrowLeft size={16} aria-hidden="true" />My orders
        </Link>
      </div>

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
          <OrderDetailCard
            role="customer"
            order={order}
            history={detail.history || []}
            invoice={detail.invoice}
            customerName={customerName}
            customerMobile={customerMobile}
            linkedAccount
            headerSubtitle={headerSubtitle}
            headerAvatar={order.shopName || order.shopImageUrl
              ? <ShopAvatar src={order.shopImageUrl} name={order.shopName || 'Laundry shop'} size={48} />
              : null}
            statusAction={<button
              type="button"
              disabled={loading}
              onClick={() => setReload((value) => value + 1)}
              className="btn-secondary min-h-9 px-3 text-xs"
            >
              <RefreshCw size={14} className={loading ? 'animate-spin' : ''} />Refresh status
            </button>}
            paymentActions={<>
              {payError && (
                <p role="alert" className="w-full rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs leading-5 text-rose-800">
                  {payError}
                </p>
              )}
              {sharedLink && (
                <button
                  type="button"
                  onClick={() => void payWithPayPal()}
                  className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white"
                >
                  <ExternalLink size={16} />
                  Pay with PayPal
                </button>
              )}
              {payEligible && (
                <button
                  type="button"
                  disabled={payBusy}
                  onClick={() => void payWithPayPal()}
                  className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-brand px-4 text-sm font-semibold text-white disabled:opacity-60"
                >
                  {payBusy ? <LoaderCircle size={16} className="animate-spin" /> : <ExternalLink size={16} />}
                  {payBusy ? 'Opening PayPal…' : 'Pay with PayPal'}
                </button>
              )}
              {payAtClaimWaiting && (
                <p className="w-full text-xs leading-5 text-slate-600">
                  Online payment (PayPal) will be available once your order is Ready for pickup.
                </p>
              )}
              {!sharedLink && order.paymentStatus === 'PENDING' && order.paymentMethod !== 'PAYMONGO' && (
                <p className="w-full text-xs leading-5 text-slate-600">
                  This order updates to Paid automatically once your PayPal payment is completed.
                </p>
              )}
              {syncExpired && (
                <button
                  type="button"
                  onClick={refreshPaymentSync}
                  className="inline-flex min-h-8 items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <RefreshCw size={13} />Refresh payment status
                </button>
              )}
              <p className="w-full text-xs leading-5 text-slate-500">
                For updates about this order, contact {order.shopName || 'the laundry shop'} directly.
              </p>
            </>}
            rating={order.stage === 'CLAIMED' ? <RatingCard orderId={orderId} shopName={order.shopName} onToast={setToast} embedded /> : null}
          />
          {detail.invoice ? (
            <OrderDetailInvoiceCard invoice={detail.invoice} order={order} customerView />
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
