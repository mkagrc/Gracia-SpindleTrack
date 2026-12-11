import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ClipboardList, LoaderCircle, RefreshCw, Star } from 'lucide-react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import Toast from '@shared/components/Toast.jsx';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';
import { createClientRequestId } from '@shared/components/OrdersPages.jsx';
import { formatPeso } from '@shared/utils/formatters.js';
import { savePendingPayPalOrder } from '@features/payment/paypal/paypalSession.js';
import usePaymentSync from '@features/payment/services/usePaymentSync.js';
import { createCustomerPayPalOrder } from '@features/payment/paypal/paypalApi.js';
import PayPalButton from '@features/payment/paypal/PayPalButton.jsx';
import { sharedPayPalLinkUrl, startPayPalPayment } from '@features/payment/paypal/paymentLink.js';
import { Card, EmptyState, PaymentBadge, StageBadge } from '@shared/components/BentoUI.jsx';
import HeroBand from '@features/customer/components/HeroBand.jsx';
import LatestOrderCard, { LatestOrderEmpty, LatestOrderSkeleton } from '@features/customer/components/LatestOrderCard.jsx';
import InlineAlert from '@shared/components/InlineAlert.jsx';
import ShopAvatar from '@shared/components/ShopAvatar.jsx';
import useCustomerDashboard from '@features/customer/hooks/useCustomerDashboard.js';
import useLiveOrderStatus from '@shared/hooks/useLiveOrderStatus.js';
import { applyLiveStages } from '@shared/services/orderStatusRealtime.js';
import { normalizeOrderStatus } from '@shared/utils/orderStatus.js';

function Loading({ label = 'Loading orders\u2026' }) {
  return <div role="status" className="flex min-h-56 items-center justify-center gap-3 text-sm text-slate-500"><LoaderCircle size={20} className="animate-spin text-brand" />{label}</div>;
}

export function CustomerOrdersPage({ customerName = '' }) {
  const location = useLocation();
  const { data: dashboard, loading, error, refetch } = useCustomerDashboard(customerName);
  const [payError, setPayError] = useState('');
  const [payingOrderId, setPayingOrderId] = useState('');
  const [toast, setToast] = useState(null);
  const payRequestIds = useRef(new Map());

  const apiRows = dashboard?.orders || [];
  const liveStages = useLiveOrderStatus(apiRows.map((row) => row?.id).filter(Boolean), {
    enabled: apiRows.length > 0,
    onChange: () => { void refetch(); },
  });
  const rows = applyLiveStages(apiRows, liveStages);
  const latestStage = dashboard?.latestOrder ? liveStages[dashboard.latestOrder.id] : null;
  const latest = dashboard?.latestOrder
    ? {
      ...dashboard.latestOrder,
      status: latestStage ? normalizeOrderStatus(latestStage) : dashboard.latestOrder.status,
    }
    : null;
  const counts = {
    active: rows.filter((row) => row?.stage && row.stage !== 'CLAIMED' && row.stage !== 'CANCELLED').length,
    ready: rows.filter((row) => row?.stage === 'READY').length,
  };
  const statsLoading = loading && !dashboard;
  const firstName = customerName.trim().split(/\s+/)[0] || 'there';
  const activeOrders = rows.filter((row) => row?.stage !== 'CLAIMED');
  const claimedOrders = rows.filter((row) => row?.stage === 'CLAIMED');
  const [ratedOrders, setRatedOrders] = useState({});

  useEffect(() => {
    if (location.hash !== '#orders' || loading) return undefined;
    const timer = window.setTimeout(() => {
      document.getElementById('orders')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }, 60);
    return () => window.clearTimeout(timer);
  }, [location.hash, loading]);

  useEffect(() => {
    const claimed = rows.filter((row) => row?.stage === 'CLAIMED' && row?.id).slice(0, 24);
    if (!claimed.length) { setRatedOrders({}); return undefined; }
    let active = true;
    void Promise.all(claimed.map((row) => (
      api.get(`/api/me/orders/${encodeURIComponent(row.id)}/rating`)
        .then(({ data }) => [row.id, Boolean(data && typeof data === 'object' && data.stars)])
        .catch(() => [row.id, true])
    ))).then((entries) => { if (active) setRatedOrders(Object.fromEntries(entries)); });
    return () => { active = false; };
  }, [rows]);

  const { syncExpired, refreshPaymentSync } = usePaymentSync({
    orders: rows,
    syncUrl: (row) => `/api/me/orders/${encodeURIComponent(row.id)}/payments/paypal-sync`,
    onPaid: () => { setToast({ type: 'success', message: 'Payment received.' }); void refetch(); },
  });

  const payWithPayPal = async (order) => {
    if (!order?.id) return;
    setPayingOrderId(order.id);
    setPayError('');
    try {
      const result = await startPayPalPayment({
        order,
        createOrder: (target) => {
          let clientRequestId = payRequestIds.current.get(target.id);
          if (!clientRequestId) { clientRequestId = createClientRequestId(); payRequestIds.current.set(target.id, clientRequestId); }
          return createCustomerPayPalOrder(target.id, clientRequestId);
        },
      });
      if (result.mode !== 'create') return;
      const data = result.data;
      const approvalUrl = data.approvalUrl || data.paymentLinkUrl;
      const paypalOrderId = data.paypalOrderId || data.paymentLinkId;
      savePendingPayPalOrder(typeof window !== 'undefined' ? window.sessionStorage : null, {
        flow: 'customer',
        orderId: order.id,
        orderCode: order.code || order.orderCode || '',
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

  const renderOrdersTable = (orders, emptyTitle, emptyCopy) => {
    if (loading) return <Loading label={'Loading your orders\u2026'} />;
    if (!orders.length) {
      return <EmptyState icon={ClipboardList} title={emptyTitle}>{emptyCopy}</EmptyState>;
    }
    return (
      <div className="customer-orders-scroll">
        <table className="customer-orders-table">
          <thead>
            <tr>
              <th scope="col">Order</th>
              <th scope="col">Status</th>
              <th scope="col" className="is-total">Total</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((order) => (
              <ClickableOrderRow
                as="tr"
                key={order.id}
                to={`/customer/orders/${encodeURIComponent(order.id)}`}
                className="customer-order-row"
                aria-label={`Open order ${order.orderCode} at ${order.shopName || 'laundry shop'}`}
              >
                <td>
                  <span className="customer-order-identity">
                    <ShopAvatar src={order.shopImageUrl} name={order.shopName || 'Laundry shop'} size={36} />
                    <span className="min-w-0">
                      <span className="block truncate text-sm font-semibold tabular-nums text-ink">{order.orderCode}</span>
                      <span className="mt-0.5 block truncate text-xs text-slate-500">{order.shopName || 'Laundry shop'}</span>
                    </span>
                  </span>
                </td>
                <td>
                  <span className="customer-order-status">
                    <StageBadge stage={order.stage} />
                    <PaymentBadge status={order.paymentStatus} />
                    {sharedPayPalLinkUrl(order) && (
                      <PayPalButton loading={payingOrderId === order.id} onClick={() => void payWithPayPal(order)} />
                    )}
                    {order.stage === 'CLAIMED' && ratedOrders[order.id] === false && (
                      <span className="rating-prompt"><Star size={11} aria-hidden="true" />Rate shop</span>
                    )}
                  </span>
                </td>
                <td className="customer-order-total">{formatPeso(order.totalPrice)}</td>
              </ClickableOrderRow>
            ))}
          </tbody>
        </table>
      </div>
    );
  };

  return <>
    <Toast type={toast?.type} message={toast?.message} onDismiss={() => setToast(null)} />
    <div className="customer-dashboard-top">
      <HeroBand
        username={firstName}
        activeCount={counts.active}
        readyCount={counts.ready}
        loading={statsLoading}
      />
      <div className="customer-dashboard-content">
        {error && (
          <InlineAlert
            message="We couldn't load your dashboard."
            action={<button type="button" className="inline-alert-action" onClick={() => refetch({ silent: false })}>Retry</button>}
          />
        )}
        {!error || dashboard ? (
          statsLoading
            ? <LatestOrderSkeleton />
            : latest
              ? <LatestOrderCard order={latest} onPay={payWithPayPal} paying={payingOrderId === latest.id} />
              : <LatestOrderEmpty />
        ) : null}
        {payError && (
          <InlineAlert
            message="Payment could not be completed. Please try again."
            action={<button type="button" className="inline-alert-action" onClick={() => setPayError('')}>Dismiss</button>}
          />
        )}
      </div>
    </div>

    <div className="mt-6 grid items-stretch gap-6 lg:grid-cols-2">
      <Card
        id="orders"
        className="customer-orders-card min-w-0 scroll-mt-24"
        title={<><span className="block text-[11px] font-bold uppercase tracking-[0.16em] text-[#1D4ED8]">Your laundry</span><span className="mt-1 block">My orders</span></>}
        action={(
          <div className="flex flex-wrap items-center gap-2">
            {syncExpired && <button type="button" onClick={refreshPaymentSync} className="btn-secondary min-h-9 px-3 text-xs"><RefreshCw size={14} aria-hidden="true" />Payment status</button>}
            <button type="button" disabled={loading} onClick={() => refetch()} className="btn-secondary min-h-9 px-3 text-xs"><RefreshCw size={14} className={loading ? 'animate-spin' : ''} aria-hidden="true" />Refresh</button>
            <Link to="/customer/orders" className="text-xs font-semibold text-[#1D4ED8] hover:text-[#2563EB]">View all</Link>
          </div>
        )}
      >
        <div aria-live="polite">{renderOrdersTable(activeOrders, 'No active orders.', 'Orders in progress will show up here while the shop works on them.')}</div>
      </Card>

      <Card
        className="customer-orders-card min-w-0"
        title={<><span className="block text-[11px] font-bold uppercase tracking-[0.16em] text-[#1D4ED8]">Your laundry</span><span className="mt-1 block">Order history</span></>}
        action={<span className="text-xs font-semibold text-slate-500">{loading ? '\u2014' : `${claimedOrders.length} claimed`}</span>}
      >
        <div aria-live="polite">{renderOrdersTable(claimedOrders, 'No claimed orders yet.', 'Once you pick up an order it moves here for your records.')}</div>
      </Card>
    </div>

    <div className="mt-6 rounded-[18px] border border-[#DBEAFE] bg-[#EAF2FE] px-5 py-3.5 text-sm leading-6 text-[#1E3A8A]/80">
      <span className="font-semibold text-ink">Order missing?</span> Account orders appear after shop staff link your verified email. Walk-in orders are tracked separately with the order code and mobile number.
    </div>
  </>;
}
export default CustomerOrdersPage;
