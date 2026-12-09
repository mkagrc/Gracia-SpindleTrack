import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, ExternalLink, FileText, LoaderCircle, RefreshCw, Search } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { formatDateTime } from '@shared/utils/formatters.js';
import { normalizeLookupCode, normalizeLookupMobile } from '@features/welcome/utils/publicOrderLookup.js';
import { writePublicLookupCredentials } from '@shared/services/publicLookupSession.js';
import { savePendingPayPalOrder } from '@features/payment/paypal/paypalSession.js';
import useWalkInLookup from '@features/welcome/hooks/useWalkInLookup.js';
import { stageDisplayLabel } from '@shared/OrderStepper/OrderStatusTracker.jsx';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';
import OrderQuantityBadge from '@shared/components/OrderQuantityBadge.jsx';
import { Card, PageHeader } from '@shared/components/BentoUI.jsx';
import { isPayPalCheckoutEligible } from '@shared/utils/orderPageData.js';
import InvoiceSection from '@shared/components/InvoiceSection.jsx';
import { downloadInvoicePdf } from '@shared/utils/invoicePdf.js';

function createClientRequestId(cryptoSource = globalThis.crypto) {
  if (cryptoSource?.randomUUID) return cryptoSource.randomUUID();
  if (!cryptoSource?.getRandomValues) throw new Error('Secure UUID generation is unavailable.');
  const bytes = cryptoSource.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function sessionStorageOrNull() {
  try { return typeof window === 'undefined' ? null : window.sessionStorage; }
  catch { return null; }
}

export default function PublicOrderLookupPage() {
  const {
    orderCode,
    setOrderCode,
    mobile,
    setMobile,
    result,
    busy,
    error,
    refreshError,
    lastUpdated,
    lookup,
    trackAnother,
  } = useWalkInLookup({ pollIntervalMs: 10_000 });
  const [payBusy, setPayBusy] = useState(false);
  const [payError, setPayError] = useState('');
  const [invoice, setInvoice] = useState(null);
  const [invoiceBusy, setInvoiceBusy] = useState(false);
  const [invoiceError, setInvoiceError] = useState('');
  const payRequestIdRef = useRef('');
  const claimed = result?.currentStage === 'CLAIMED';

  useEffect(() => {
    setInvoice(null);
    setInvoiceError('');
  }, [result?.orderCode]);

  const submit = (event) => { event.preventDefault(); void lookup(orderCode, mobile); };
  const handleTrackAnother = () => {
    payRequestIdRef.current = '';
    setPayError('');
    setInvoice(null);
    setInvoiceError('');
    trackAnother();
  };

  const openInvoice = async () => {
    setInvoiceBusy(true);
    setInvoiceError('');
    try {
      const { data } = await api.post('/api/public/orders/invoice', {
        orderCode: normalizeLookupCode(orderCode),
        mobileNumber: normalizeLookupMobile(mobile),
      });
      setInvoice(data);
    } catch (reason) {
      setInvoiceError(apiErrorMessage(reason, 'Invoice could not be loaded. Please try again.'));
    } finally {
      setInvoiceBusy(false);
    }
  };
  const payEligible = isPayPalCheckoutEligible(result);
  const payAtClaimWaiting = result && result.paymentStatus !== 'PAID'
    && result.paymentMethodPreference === 'ONLINE'
    && result.paymentTiming === 'PAY_AT_CLAIM'
    && result.currentStage !== 'READY'
    && result.currentStage !== 'CLAIMED';

  const payWithPayPal = async () => {
    const cleanCode = normalizeLookupCode(orderCode);
    const cleanMobile = normalizeLookupMobile(mobile);
    if (!cleanCode || !cleanMobile) return;
    setPayBusy(true);
    setPayError('');
    try {
      if (!payRequestIdRef.current) payRequestIdRef.current = createClientRequestId();
      writePublicLookupCredentials(sessionStorageOrNull(), { orderCode: String(orderCode).trim(), mobile: String(mobile).trim() });
      const { data } = await api.post('/api/public/orders/paypal-order', {
        orderCode: cleanCode,
        mobile: cleanMobile,
        clientRequestId: payRequestIdRef.current,
      });
      savePendingPayPalOrder(sessionStorageOrNull(), {
        flow: 'public',
        orderId: '',
        orderCode: cleanCode,
        paypalOrderId: data.paypalOrderId || '',
      });
      if (data.approvalUrl && typeof window !== 'undefined') {
        window.location.assign(data.approvalUrl);
        return;
      }
      setPayError('PayPal checkout link is unavailable. Please try again.');
    } catch (reason) {
      payRequestIdRef.current = '';
      setPayError(apiErrorMessage(reason, 'PayPal checkout could not be started.'));
    } finally {
      setPayBusy(false);
    }
  };

  return <div className={`mx-auto flex w-full flex-1 flex-col bg-canvas px-5 py-10 text-slate-900 sm:px-8 sm:py-14 ${invoice ? 'max-w-[1180px]' : 'max-w-2xl'}`}>
    <div className="w-full flex-1">
      <PageHeader
        eyebrow="Walk-in tracking"
        title="Track your laundry"
        description="Enter the order code and the mobile number provided to the shop. For your privacy, the result shows only a masked number and order progress."
      />
      <Card><form onSubmit={submit} className="grid gap-4 sm:grid-cols-2">
        <label className="text-sm font-medium text-slate-700">Order code<input required maxLength={32} autoComplete="off" value={orderCode} onChange={(event) => setOrderCode(event.target.value)} placeholder="e.g. O-000123" className="field-input mt-1.5" /></label>
        <label className="text-sm font-medium text-slate-700">Mobile number<input required type="tel" maxLength={32} autoComplete="tel" value={mobile} onChange={(event) => setMobile(event.target.value)} placeholder="Number given to the shop" className="field-input mt-1.5" /></label>
        <button disabled={busy} className="btn-primary min-h-12 justify-center sm:col-span-2">{busy ? <><LoaderCircle size={18} className="animate-spin" />Looking up…</> : <><Search size={17} />Find my order</>}</button>
      </form>{error && <p role="alert" className="mt-4 rounded-xl border border-red-200 bg-red-50 p-3 text-sm leading-5 text-red-800">{error}</p>}</Card>
      {result && <div className={`mt-6 grid gap-6 ${invoice ? 'lg:grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)] lg:items-start' : ''}`}>
      <Card aria-live="polite">
        <div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-bold uppercase tracking-[.16em] text-slate-400">Order code</p><h2 className="mt-1 text-2xl font-semibold">{result.orderCode}</h2><p className="mt-1 text-sm text-slate-500">Mobile ending {String(result.maskedMobile || '').slice(-4)}</p></div><span className="badge badge-brand">{stageDisplayLabel(result.currentStage)}</span></div>
        <div className="mt-5 rounded-xl bg-slate-50 p-3"><p className="text-xs font-semibold uppercase tracking-wide text-slate-400">Quantity</p><div className="mt-1 text-sm font-semibold"><OrderQuantityBadge order={result} showActualWeight={false} /></div></div>
        <div className="mt-6"><h3 className="mb-3 text-sm font-semibold">Order status</h3><OrderStepper status={result.currentStage} variant="detail" stageHistory={result.stageHistory || []} /></div>
        <div className="mt-6 border-t border-line pt-5"><div className="flex flex-wrap items-center justify-between gap-2"><h3 className="text-sm font-semibold">Payment status</h3><span className={`badge ${result.paymentStatus === 'PAID' ? 'badge-success' : result.paymentStatus === 'PENDING' ? 'badge-info' : 'badge-warning'}`}>{result.paymentStatus === 'PAID' ? 'Paid' : result.paymentStatus === 'PENDING' ? 'Pending online' : 'Unpaid'}</span></div>{payError && <p role="alert" className="mt-3 rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-800">{payError}</p>}{payEligible && <div className="mt-4"><button type="button" disabled={payBusy} onClick={() => void payWithPayPal()} className="btn-accent min-h-11 px-5 text-sm">{payBusy ? <LoaderCircle size={16} className="animate-spin" /> : <ExternalLink size={16} />}{payBusy ? 'Opening PayPal…' : 'Pay with PayPal'}</button></div>}{payAtClaimWaiting && <p className="mt-3 text-xs text-slate-500">Online payment (PayPal) will be available here when your order is Ready for pickup.</p>}</div>
        <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4"><p className="text-xs text-slate-400">{lastUpdated ? `Updated ${formatDateTime(new Date(lastUpdated).toISOString())}. ` : ''}{claimed ? 'This order has been picked up.' : 'Auto-refreshes every 10 seconds while this tab is visible.'}</p><div className="flex flex-wrap gap-2">{claimed ? <button type="button" disabled={invoiceBusy} onClick={() => void openInvoice()} className="btn-primary min-h-10 px-3 text-sm">{invoiceBusy ? <LoaderCircle size={15} className="animate-spin" /> : <FileText size={15} />}View invoice</button> : <button type="button" disabled={busy} onClick={() => void lookup(orderCode, mobile)} className="btn-secondary min-h-10 px-3 text-sm"><RefreshCw size={15} className={busy ? 'animate-spin' : ''} />Refresh status</button>}<button type="button" disabled={busy} onClick={handleTrackAnother} className="btn-secondary min-h-10 px-3 text-sm">Track another order</button></div></div>
        {invoiceError && <div className="mt-2 flex flex-wrap items-center gap-2"><p role="alert" className="text-xs text-rose-700">{invoiceError}</p><button type="button" disabled={invoiceBusy} onClick={() => void openInvoice()} className="text-xs font-semibold text-brand underline underline-offset-2">Retry</button></div>}
        {refreshError && <p role="status" className="mt-2 text-xs text-amber-700">{refreshError}</p>}
      </Card>
      {invoice && <div className="invoice-panel min-w-0">
        <InvoiceSection
          invoice={invoice}
          order={invoice}
          claimedAt={invoice.claimedAt}
          compactTable
          onClose={() => { setInvoice(null); setInvoiceError(''); }}
          onDownloadPdf={() => downloadInvoicePdf(invoice)}
        />
      </div>}
      </div>}
      <p className="mt-6 text-xs leading-5 text-slate-400">For privacy, the lookup does not display your name, full mobile number, shop details, notes, or order price. Lookup details stay in this tab session only. Need help? Contact the laundry shop.</p>
      <Link to="/" className="mt-6 inline-flex items-center gap-1 text-sm font-semibold text-brand hover:text-brand-800">Back to SpindleTrack <ArrowRight size={15} /></Link>
    </div>
  </div>;
}
