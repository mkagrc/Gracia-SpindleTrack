import { Link } from 'react-router-dom';
import { ShoppingBag } from 'lucide-react';
import ClickableOrderRow from '@shared/components/ClickableOrderRow.jsx';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';
import PaymentBadge from '@features/payment/paypal/PaymentBadge.jsx';
import PayPalButton from '@features/payment/paypal/PayPalButton.jsx';
import { sharedPayPalLinkUrl } from '@features/payment/paypal/paymentLink.js';
import Skeleton from '@shared/components/Skeleton.jsx';
import { formatCurrencyPHP } from '@shared/utils/format.js';
import { normalizeOrderStatus, orderStatusUi } from '@shared/utils/orderStatus.js';

export default function LatestOrderCard({ order, onPay, paying = false }) {
  if (!order) return null;
  const status = normalizeOrderStatus(order.status);
  const statusUi = orderStatusUi(status);
  const cancelled = status === 'CANCELLED';
  const claimed = status === 'CLAIMED';
  const showPayPal = Boolean(sharedPayPalLinkUrl(order))
    || (order.paymentStatus === 'UNPAID' && !cancelled && !claimed);
  const detailPath = `/customer/orders/${encodeURIComponent(order.id)}`;

  return (
    <ClickableOrderRow as="section" to={detailPath} aria-labelledby="latest-order-heading" className="latest-order-shell">
      <div className="latest-order-summary">
        <div className="latest-order-summary-top">
          <p className="latest-order-eyebrow" title={order.shopName}>Latest order · {order.shopName}</p>
          <h2 id="latest-order-heading">{statusUi.title}</h2>
          <p className="latest-order-line" title={`${order.code} · ${order.branchName}`}>
            {order.code} · {order.branchName}
          </p>
        </div>
        <div className="latest-order-total-group">
          <p className="latest-order-total-label">Total</p>
          <div className="latest-order-total-row">
            <span className="latest-order-total">{formatCurrencyPHP(order.total)}</span>
            <PaymentBadge status={order.paymentStatus} />
          </div>
        </div>
      </div>

      <div className="latest-order-progress">
        <div className="latest-order-progress-body">
          {cancelled
            ? <p className="latest-order-cancelled">This order was cancelled.</p>
            : <OrderStepper status={status} />}
        </div>
        <div className="latest-order-actions">
          {showPayPal && (
            <PayPalButton loading={paying} onClick={() => onPay?.(order)} />
          )}
          <Link to={detailPath} className="customer-secondary-button">
            View order details
          </Link>
        </div>
      </div>
    </ClickableOrderRow>
  );
}

export function LatestOrderSkeleton() {
  return (
    <section aria-busy="true" aria-label="Loading your latest order" className="latest-order-shell is-loading">
      <div className="latest-order-summary">
        <div>
          <Skeleton width={150} height={10} className="on-dark" />
          <Skeleton width={190} height={26} className="on-dark" style={{ marginTop: 12 }} />
          <Skeleton width={220} height={11} className="on-dark" style={{ marginTop: 12 }} />
        </div>
        <div>
          <Skeleton width={54} height={10} className="on-dark" />
          <Skeleton width={130} height={30} className="on-dark" style={{ marginTop: 8 }} />
        </div>
      </div>
      <div className="latest-order-progress">
        <Skeleton width="100%" height={58} radius={12} />
        <div className="latest-order-actions">
          <Skeleton width={150} height={40} radius={10} />
          <Skeleton width={150} height={40} radius={10} />
        </div>
      </div>
    </section>
  );
}

export function LatestOrderEmpty() {
  return (
    <section aria-labelledby="latest-order-heading" className="latest-order-empty">
      <span className="latest-order-empty-icon" aria-hidden="true"><ShoppingBag size={22} /></span>
      <h2 id="latest-order-heading">No orders yet</h2>
      <p>Find a laundry shop near you and place your first order.</p>
      <Link to="/shops" className="customer-primary-button">Find a shop</Link>
    </section>
  );
}
