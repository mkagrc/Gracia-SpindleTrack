import { formatOrderPaymentMethod, formatPaidAt, formatPeso } from '@shared/utils/formatters.js';
import {
  billedWeightNote,
  billingTypeBadgeLabel,
  formatKgValue,
  formatOrderQuantity,
  normalizeBillingType,
} from '@shared/utils/orderPricing.js';
import { Card, PaymentBadge } from '@shared/components/BentoUI.jsx';

function quantityDetail(order, invoice) {
  const type = normalizeBillingType({
    billingType: order?.billingType || order?.service?.billingType || order?.quantityUnit || order?.unit,
  });
  const billed = Number(invoice?.billedWeightKg);
  const actual = Number(invoice?.actualWeightKg ?? invoice?.quantity);
  const raised = type === 'PER_KG' && Number.isFinite(billed) && Number.isFinite(actual) && billed > actual;
  return {
    text: raised
      ? `Weight: ${formatKgValue(billed)} kg`
      : formatOrderQuantity(order),
    note: raised ? billedWeightNote(invoice) : '',
    badge: billingTypeBadgeLabel(order) || (type === 'FLAT' ? 'Flat rate' : ''),
  };
}

export default function OrderSummaryCard({ order, mode = 'staff', invoice = null, paymentActions = null, className = '' }) {
  if (!order) return null;
  const quantity = quantityDetail(order, invoice);
  const paid = order.paymentStatus === 'PAID';
  const pending = order.paymentStatus === 'PENDING';
  const preference = order.paymentMethodPreference || null;
  const timing = order.paymentTiming || 'PAY_AT_CLAIM';
  const mainLine = paid
    ? `Paid by ${order.paymentMethod ? formatOrderPaymentMethod(order) : '—'}`
    : pending
      ? (order.paymentMethod === 'PAYMONGO' ? 'Legacy PayMongo link pending' : 'PayPal payment pending (waiting for customer)')
      : 'Unpaid — payment due';

  return (
    <Card title="Order summary" className={`order-summary-card ${className}`}>
      <section aria-label="Service">
        <dl className="order-summary-grid">
          <div className="min-w-0">
            <dt className="order-summary-label">Service</dt>
            <dd className="order-summary-value order-summary-service-name">{order.serviceName || '—'}</dd>
          </div>
          <div className="min-w-0">
            <dt className="order-summary-label">Quantity</dt>
            <dd className="order-summary-qty">
              {quantity.badge && <span className="order-summary-chip">{quantity.badge}</span>}
              <span className="order-summary-value">{quantity.text}</span>
              {quantity.note && <span className="order-summary-note">{quantity.note}</span>}
            </dd>
          </div>
          <div className="min-w-0">
            <dt className="order-summary-label">Total price</dt>
            <dd className="order-summary-value">{formatPeso(order.totalPrice)}</dd>
          </div>
        </dl>
        {order.notes && (
          <div className="order-summary-notes">
            <p className="order-summary-label">Notes</p>
            <p className="mt-1 whitespace-pre-wrap text-sm">{order.notes}</p>
          </div>
        )}
      </section>

      <div className="order-summary-divider" role="presentation" />

      <section aria-label="Payment">
        <div className="order-summary-payment-head">
          <p className="order-summary-payment-line">{mainLine}</p>
          <PaymentBadge status={order.paymentStatus} />
        </div>
        <dl className="order-summary-meta">
          <div className="order-summary-meta-row">
            <dt className="order-summary-meta-key">Chosen method</dt>
            <dd>{preference === 'ONLINE' ? 'Online payment (PayPal)' : preference === 'CASH' ? 'Cash' : 'Not specified (both available)'}</dd>
          </div>
          <div className="order-summary-meta-row">
            <dt className="order-summary-meta-key">Timing</dt>
            <dd>{timing === 'PAY_AT_CLAIM' ? 'Pay when claiming the laundry' : 'Pay now'}</dd>
          </div>
          {paid && (
            <div className="order-summary-meta-row">
              <dt className="order-summary-meta-key">Paid date</dt>
              <dd>{formatPaidAt(order.paidAt)}</dd>
            </div>
          )}
          {paid && order.paidByName && (
            <div className="order-summary-meta-row">
              <dt className="order-summary-meta-key">Recorded by</dt>
              <dd>{order.paidByName}</dd>
            </div>
          )}
        </dl>
        {mode === 'staff' && paymentActions && <div className="order-summary-actions">{paymentActions}</div>}
      </section>
    </Card>
  );
}
