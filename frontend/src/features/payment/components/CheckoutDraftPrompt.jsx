import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { onValue, ref as databaseRef } from 'firebase/database';
import { BadgeCheck, ChevronRight, Clock3, LoaderCircle, RefreshCw, ShieldCheck, Store, X } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { useAuth } from '@shared/services/AuthContext.jsx';
import { database } from '@shared/services/firebase.js';
import { createClientRequestId } from '@shared/components/OrdersPages.jsx';
import { formatPeso } from '@shared/utils/formatters.js';
import {
  createCheckoutDraftPayPalOrder,
  syncCheckoutDraftPayment,
} from '@features/payment/paypal/paypalApi.js';
import { savePendingPayPalOrder } from '@features/payment/paypal/paypalSession.js';
import { draftOrdersHref } from '@features/payment/paypal/checkoutDraftReturn.js';

function QuantityAmount({ quantity, unit }) {
  const value = Number(quantity);
  const display = Number.isFinite(value) ? value.toLocaleString('en-PH', { maximumFractionDigits: 2 }) : '—';
  return <span className="tabular-nums">{display}{unit ? ` ${unit}` : ''}</span>;
}

function draftStatusCopy(status) {
  if (status === 'PAID') {
    return {
      tone: 'border-emerald-200 bg-emerald-50 text-emerald-900',
      label: 'Payment received',
      detail: 'The shop will create your order from this checkout. You can close this window.',
    };
  }
  if (status === 'PAYMENT_PENDING') {
    return {
      tone: 'border-sky-200 bg-sky-50 text-sky-900',
      label: 'PayPal payment in progress',
      detail: 'Complete the approval in PayPal. If you already paid, refresh the status with the button below.',
    };
  }
  return {
    tone: 'border-amber-200 bg-amber-50 text-amber-900',
    label: 'Waiting for your payment',
    detail: 'The shop prepared this checkout. Review the order and pay with PayPal to confirm it.',
  };
}

export default function CheckoutDraftPrompt() {
  const { firebaseUser, session } = useAuth();
  const location = useLocation();
  const [draft, setDraft] = useState(null);
  const [dismissedId, setDismissedId] = useState('');
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const payRequestIds = useRef(new Map());

  const refresh = useCallback(async () => {
    if (!firebaseUser?.uid) return;
    try {
      const response = await api.get('/api/me/checkout-drafts/active');
      setDraft(response.status === 204 ? null : response.data || null);
    } catch {
      // Keep the last known checkout; the API surfaces real errors on action.
    }
  }, [firebaseUser?.uid]);

  useEffect(() => {
    if (session?.role !== 'CUSTOMER' || !firebaseUser?.emailVerified) {
      setDraft(null);
      return undefined;
    }
    void refresh();
    return undefined;
  }, [session?.role, firebaseUser?.emailVerified, refresh]);

  useEffect(() => {
    if (session?.role !== 'CUSTOMER' || !firebaseUser?.uid || !database) return undefined;
    const unsubscribe = onValue(
      databaseRef(database, `checkoutDrafts/customers/${firebaseUser.uid}`),
      () => { void refresh(); },
      () => { /* Permission or network errors fall back to the REST value. */ },
    );
    return unsubscribe;
  }, [session?.role, firebaseUser?.uid, refresh]);

  useEffect(() => {
    if (session?.role !== 'CUSTOMER') return undefined;
    const onVisible = () => {
      if (typeof document !== 'undefined' && document.visibilityState === 'visible') void refresh();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, [session?.role, refresh]);

  // The PayPal return page already shows the receipt and the My orders link.
  if (location.pathname.startsWith('/paypal/')) return null;
  if (!draft?.id || dismissedId === draft.id) return null;

  const status = String(draft.status || 'AWAITING_PAYMENT');
  const copy = draftStatusCopy(status);
  const visible = ['AWAITING_PAYMENT', 'PAYMENT_PENDING', 'PAID'].includes(status);
  if (!visible) return null;
  const paid = status === 'PAID';
  const expiresAt = draft.expiresAt ? new Date(draft.expiresAt) : null;

  const pay = async () => {
    setBusy('pay');
    setError('');
    try {
      let requestId = payRequestIds.current.get(draft.id);
      if (!requestId) {
        requestId = createClientRequestId();
        payRequestIds.current.set(draft.id, requestId);
      }
      const result = await createCheckoutDraftPayPalOrder(draft.id, requestId);
      const approvalUrl = result?.approvalUrl || result?.paymentLinkUrl;
      const paypalOrderId = result?.paypalOrderId || result?.paymentLinkId || '';
      savePendingPayPalOrder(typeof window !== 'undefined' ? window.sessionStorage : null, {
        flow: 'draft',
        draftId: draft.id,
        paypalOrderId,
      });
      if (approvalUrl && typeof window !== 'undefined') {
        window.location.assign(approvalUrl);
        return;
      }
      setError('PayPal checkout link is unavailable. Please try again.');
    } catch (reason) {
      payRequestIds.current.delete(draft.id);
      setError(apiErrorMessage(reason, 'PayPal checkout could not be started.'));
    } finally {
      setBusy('');
    }
  };

  const syncPayment = async () => {
    setBusy('sync');
    setError('');
    try {
      await syncCheckoutDraftPayment(draft.id);
      await refresh();
    } catch (reason) {
      setError(apiErrorMessage(reason, 'Could not refresh the payment status.'));
    } finally {
      setBusy('');
    }
  };

  const decline = async () => {
    setBusy('decline');
    setError('');
    try {
      await api.post(`/api/me/checkout-drafts/${encodeURIComponent(draft.id)}/decline`);
      setDraft(null);
    } catch (reason) {
      setError(apiErrorMessage(reason, 'The checkout could not be declined.'));
    } finally {
      setBusy('');
    }
  };

  return (
    <div role="dialog" aria-modal="true" aria-labelledby="checkout-draft-title" className="fixed inset-0 z-50 grid place-items-center bg-slate-950/45 p-4">
      <section className="w-full max-w-lg overflow-hidden rounded-[22px] bg-white shadow-2xl">
        <header className="flex items-start justify-between gap-3 border-b border-slate-100 bg-[linear-gradient(160deg,#0A2342_0%,#0E3357_100%)] px-5 py-4 text-white sm:px-6">
          <div className="min-w-0">
            <p className="text-[10px] font-bold uppercase tracking-[.16em] text-brand-100">Checkout request</p>
            <h2 id="checkout-draft-title" className="mt-1 truncate text-lg font-semibold">{draft.shopName || 'Laundry shop'}</h2>
            <p className="mt-1 flex items-center gap-1.5 text-xs text-brand-100"><Store size={13} aria-hidden="true" />Prepared by {draft.createdByName || 'shop staff'}</p>
          </div>
          <button type="button" onClick={() => setDismissedId(draft.id)} aria-label="Close checkout request" className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-white/10 text-white hover:bg-white/20">
            <X size={18} aria-hidden="true" />
          </button>
        </header>

        <div className="max-h-[70vh] space-y-4 overflow-y-auto px-5 py-5 sm:px-6">
          <div className={`rounded-2xl border px-4 py-3 ${copy.tone}`} role="status">
            <p className="flex items-center gap-2 text-sm font-semibold">
              {paid ? <BadgeCheck size={17} aria-hidden="true" /> : <Clock3 size={17} aria-hidden="true" />}
              {copy.label}
            </p>
            <p className="mt-1 text-xs leading-5">{copy.detail}</p>
          </div>

          <dl className="space-y-2 text-sm">
            <div className="flex justify-between gap-3">
              <dt className="text-slate-600">{draft.serviceName || 'Service'} <span className="text-slate-400">×</span> <QuantityAmount quantity={draft.quantity} unit={draft.quantityUnit} /></dt>
              <dd className="shrink-0 font-semibold tabular-nums text-ink">{formatPeso(draft.serviceSubtotal)}</dd>
            </div>
            {(draft.addOns || []).map((line, index) => (
              <div key={line.id || `${line.name}-${index}`} className="flex justify-between gap-3">
                <dt className="min-w-0 truncate text-slate-600">{line.name || 'Add-on'} <span className="text-slate-400">×</span> {line.quantity}</dt>
                <dd className="shrink-0 font-semibold tabular-nums text-ink">{formatPeso(line.lineTotal)}</dd>
              </div>
            ))}
            <div className="flex justify-between gap-3 border-t border-slate-100 pt-3 text-base">
              <dt className="font-semibold text-ink">Total</dt>
              <dd className="font-bold tabular-nums text-ink">{formatPeso(draft.totalPrice)}</dd>
            </div>
          </dl>

          {draft.notes && <p className="rounded-xl bg-slate-50 px-3 py-2 text-xs leading-5 text-slate-600">Note from shop: {draft.notes}</p>}

          {error && <p role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-sm text-rose-800">{error}</p>}

          {!paid && expiresAt && (
            <p className="flex items-center gap-1.5 text-xs text-slate-500">
              <Clock3 size={13} aria-hidden="true" />
              Pay by {expiresAt.toLocaleTimeString('en-PH', { hour: 'numeric', minute: '2-digit' })} — ask the shop for a new checkout if it expires.
            </p>
          )}
        </div>

        <footer className="flex flex-wrap items-center gap-2 border-t border-slate-100 px-5 py-4 sm:px-6">
          {!paid && (
            <button type="button" onClick={() => void pay()} disabled={Boolean(busy)} className="customer-paypal-button min-h-11 flex-1 justify-center">
              {busy === 'pay' ? <LoaderCircle size={16} className="animate-spin" aria-hidden="true" /> : <ShieldCheck size={16} aria-hidden="true" />}
              {busy === 'pay' ? 'Opening PayPal…' : 'Pay with PayPal'}
            </button>
          )}
          {status === 'PAYMENT_PENDING' && (
            <button type="button" onClick={() => void syncPayment()} disabled={Boolean(busy)} className="inline-flex min-h-11 items-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50">
              {busy === 'sync' ? <LoaderCircle size={15} className="animate-spin" aria-hidden="true" /> : <RefreshCw size={15} aria-hidden="true" />}
              I already paid
            </button>
          )}
          {paid ? (
            <>
              <Link
                to={draftOrdersHref(draft.orderId)}
                onClick={() => setDismissedId(draft.id)}
                className="inline-flex min-h-11 flex-1 items-center justify-center gap-1.5 rounded-xl bg-brand px-4 text-sm font-semibold text-white hover:bg-brand-700"
              >
                Go to My orders<ChevronRight size={16} aria-hidden="true" />
              </Link>
              <button type="button" onClick={() => setDismissedId(draft.id)} className="inline-flex min-h-11 items-center rounded-xl px-3 text-sm font-semibold text-slate-600 hover:bg-slate-50">Close</button>
            </>
          ) : (
            <button type="button" onClick={() => void decline()} disabled={Boolean(busy)} className="inline-flex min-h-11 items-center rounded-xl px-3 text-sm font-semibold text-rose-700 hover:bg-rose-50 disabled:opacity-50">Decline</button>
          )}
        </footer>
      </section>
    </div>
  );
}
