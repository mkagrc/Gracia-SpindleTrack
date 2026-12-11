import { useEffect, useRef, useState } from 'react';
import { BadgeCheck, MoreHorizontal, Pencil, Trash2 } from 'lucide-react';
import InvoiceSection from '@shared/components/InvoiceSection.jsx';
import OrderStepper from '@shared/OrderStepper/OrderStepper.jsx';
import { stageDisplayLabel } from '@shared/OrderStepper/OrderStatusTracker.jsx';
import { PaymentBadge, StageBadge } from '@shared/components/BentoUI.jsx';
import { orderActionAvailability } from '@shared/utils/orderActions.js';
import {
  formatDateTime,
  formatOrderPaymentMethod,
  formatPaidAt,
  formatPaymentTiming,
  formatPeso,
} from '@shared/utils/formatters.js';
import {
  billedWeightNote,
  billingTypeBadgeLabel,
  formatKgValue,
  formatOrderQuantity,
  normalizeBillingType,
} from '@shared/utils/orderPricing.js';

export const EDIT_HISTORY_ROLES = ['staff', 'owner'];

/** Staff and owner can read edit history; the customer view never renders it. */
export function canViewEditHistory(role, audit) {
  return EDIT_HISTORY_ROLES.includes(role) && Array.isArray(audit) && audit.length > 0;
}

/** Edit/delete controls are staff-only and only for unpaid, unclaimed orders without a pending payment. */
export function staffOrderControls(role, order) {
  if (role !== 'staff') return { visible: false, lockReason: '' };
  const { lockReason } = orderActionAvailability(order);
  return { visible: !lockReason, lockReason };
}

function quantityDetail(order, invoice) {
  const type = normalizeBillingType({
    billingType: order?.billingType || order?.service?.billingType || order?.quantityUnit || order?.unit,
  });
  const billed = Number(invoice?.billedWeightKg);
  const actual = Number(invoice?.actualWeightKg ?? invoice?.quantity ?? order?.quantity ?? order?.kilos);
  const raised = type === 'PER_KG' && Number.isFinite(billed) && Number.isFinite(actual) && billed > actual;
  return {
    type,
    text: raised ? `Weight: ${formatKgValue(billed)} kg` : formatOrderQuantity(order),
    note: raised ? billedWeightNote(invoice) : '',
    badge: billingTypeBadgeLabel(order) || (type === 'FLAT' ? 'Flat rate' : ''),
  };
}

function paymentLine(order, invoice, paid, pending) {
  const method = invoice?.paymentMethod || order?.paymentMethod;
  if (paid) return method ? `Paid via ${formatOrderPaymentMethod(order, method)}` : 'Paid';
  if (pending) return order?.paymentMethod === 'PAYMONGO'
    ? 'Legacy PayMongo link pending'
    : 'PayPal payment pending (waiting for customer)';
  return order?.paymentMethodPreference === 'ONLINE'
    ? 'Unpaid — online payment (PayPal)'
    : order?.paymentMethodPreference === 'CASH'
      ? 'Unpaid — cash payment'
      : 'Unpaid — payment due';
}

function chosenMethodLabel(preference) {
  return preference === 'ONLINE'
    ? 'Online payment (PayPal)'
    : preference === 'CASH'
      ? 'Cash'
      : 'Not specified (both available)';
}

function Divider() {
  return <div role="presentation" className="my-5 border-t border-line/70 sm:my-6" />;
}

function StaffOrderControls({ onEditStart, onDeleteStart }) {
  const [open, setOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const closeOnEscape = (event) => { if (event.key === 'Escape') setOpen(false); };
    const closeOnOutsideClick = (event) => {
      if (menuRef.current && !menuRef.current.contains(event.target)) setOpen(false);
    };
    document.addEventListener('keydown', closeOnEscape);
    document.addEventListener('mousedown', closeOnOutsideClick);
    return () => {
      document.removeEventListener('keydown', closeOnEscape);
      document.removeEventListener('mousedown', closeOnOutsideClick);
    };
  }, [open]);

  return (
    <div className="flex flex-wrap items-center gap-2">
      <button
        type="button"
        onClick={onEditStart}
        className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-slate-200 bg-white px-3.5 text-sm font-semibold text-slate-700 hover:bg-slate-50"
      >
        <Pencil size={15} aria-hidden="true" />Edit order
      </button>
      <div ref={menuRef} className="relative">
        <button
          type="button"
          aria-label="More order actions"
          aria-haspopup="menu"
          aria-expanded={open}
          onClick={() => setOpen((value) => !value)}
          className="grid h-10 w-10 place-items-center rounded-xl border border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
        >
          <MoreHorizontal size={18} aria-hidden="true" />
        </button>
        {open && (
          <div role="menu" aria-label="Order actions" className="absolute right-0 z-20 mt-1 w-44 overflow-hidden rounded-xl border border-line bg-surface p-1 shadow-lg">
            <button
              type="button"
              role="menuitem"
              onClick={() => { setOpen(false); onDeleteStart?.(); }}
              className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-semibold text-rose-800 hover:bg-rose-50"
            >
              <Trash2 size={15} aria-hidden="true" />Delete order
            </button>
          </div>
        )}
      </div>
    </div>
  );
}

/**
 * The shared first detail card for customer, staff and owner order pages.
 * Role differences: header subtitle/avatar (customer), stage action (staff/owner),
 * payment actions (staff/customer), staff-only edit controls, staff/owner edit history.
 */
export default function OrderDetailCard({
  role = 'staff',
  order,
  history = [],
  audit = [],
  priceLog = [],
  invoice = null,
  customerName = '',
  customerMobile = '',
  linkedAccount = false,
  headerSubtitle = '',
  headerAvatar = null,
  statusAction = null,
  stageAction = null,
  paymentActions = null,
  rating = null,
  editing = false,
  editForm = null,
  onEditStart = null,
  onDeleteStart = null,
  className = '',
}) {
  if (!order) return null;
  const customer = role === 'customer';
  const controls = staffOrderControls(role, order);
  const showHistory = canViewEditHistory(role, audit);
  const showPriceLog = !customer && Array.isArray(priceLog) && priceLog.length > 0;
  const quantity = quantityDetail(order, invoice);
  const addOns = Array.isArray(invoice?.addOns) ? invoice.addOns : [];
  const paid = order.paymentStatus === 'PAID';
  const pending = order.paymentStatus === 'PENDING';
  const total = invoice?.total ?? order.totalPrice;
  const paidAt = invoice?.paidAt ?? order.paidAt;
  const preference = order.paymentMethodPreference || null;
  const timing = order.paymentTiming || 'PAY_AT_CLAIM';
  const capacityKg = Number(invoice?.service?.capacityKg);
  const minimumKg = Number(invoice?.service?.minimumKg);
  const billingNote = quantity.note
    || (quantity.type === 'PER_LOAD' && capacityKg > 0 ? `Fits about ${formatKgValue(capacityKg)} kg per load` : '')
    || (quantity.type === 'PER_KG' && minimumKg > 0 ? `Minimum ${formatKgValue(minimumKg)} kg` : '');

  return (
    <section className={`bento-card ${className}`.trim()} aria-label="Order details">
      <header className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
        <div className="flex min-w-0 items-center gap-3">
          {headerAvatar}
          <div className="min-w-0">
            <p className="text-[11px] font-bold uppercase tracking-[0.14em] text-slate-400">{customer ? 'Your order' : 'Order'}</p>
            <h2 className="mt-1 break-words text-2xl font-semibold tracking-tight text-ink sm:text-3xl">{order.orderCode || 'Order details'}</h2>
            {headerSubtitle && <p className="mt-1 text-sm leading-6 text-slate-500">{headerSubtitle}</p>}
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <StageBadge stage={order.stage} />
          <PaymentBadge status={order.paymentStatus} />
        </div>
      </header>

      <Divider />

      <section aria-label="Customer">
        <h3 className="card-title">Customer</h3>
        <dl className="mt-3 grid gap-4 sm:grid-cols-2">
          <div className="min-w-0">
            <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Name</dt>
            <dd className="mt-1 truncate text-lg font-semibold text-ink">{customerName || '—'}</dd>
          </div>
          <div className="min-w-0">
            <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Contact number</dt>
            <dd className="mt-1 text-sm font-semibold text-slate-700">{customerMobile || '—'}</dd>
          </div>
        </dl>
        <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-2">
          {linkedAccount && (
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-800">
              <BadgeCheck size={13} aria-hidden="true" />{customer ? 'Linked to your account' : 'Linked customer account'}
            </span>
          )}
          <p className="text-xs text-slate-400">Created {formatDateTime(order.createdAt)}</p>
        </div>
      </section>

      <Divider />

      <section aria-label="Order status">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h3 className="card-title">Order status</h3>
          {statusAction}
        </div>
        <p className="mt-3 text-sm text-slate-500">Current stage: <span className="font-semibold text-ink">{stageDisplayLabel(order.stage)}</span></p>
        <div className="mt-4"><OrderStepper status={order.stage} variant="detail" stageHistory={history || []} showStaffName={!customer} /></div>
        {stageAction && <div className="mt-5 flex flex-wrap gap-3">{stageAction}</div>}
      </section>

      <Divider />

      <section aria-label="Order summary">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <h3 className="card-title">Order summary</h3>
          {role === 'staff' && (controls.visible
            ? <StaffOrderControls onEditStart={onEditStart} onDeleteStart={onDeleteStart} />
            : controls.lockReason ? <p className="max-w-sm text-xs leading-5 text-amber-800">{controls.lockReason}</p> : null)}
        </div>

        <dl className="mt-4 grid gap-4 sm:grid-cols-3">
          <div className="min-w-0">
            <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Service</dt>
            <dd className="mt-1 text-sm font-semibold text-ink">{order.serviceName || '—'}</dd>
          </div>
          <div className="min-w-0">
            <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Quantity</dt>
            <dd className="mt-1 flex flex-wrap items-center gap-2 text-sm font-semibold text-ink">
              {quantity.badge && <span className="tag">{quantity.badge}</span>}
              <span>{quantity.text}</span>
            </dd>
          </div>
          <div className="min-w-0">
            <dt className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Total price</dt>
            <dd className="mt-1 text-lg font-semibold text-ink">{formatPeso(total)}</dd>
          </div>
        </dl>
        {billingNote && <p className="mt-2 text-xs leading-5 text-slate-500">{billingNote}</p>}

        {addOns.length > 0 && (
          <div className="mt-4">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Add-ons</p>
            <ul className="mt-2 divide-y divide-line/70 rounded-xl border border-line/70">
              {addOns.map((item, index) => (
                <li key={`${item.id || item.name}-${index}`} className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 text-sm">
                  <span className="font-medium text-ink">
                    {item.name || 'Add-on'}
                    <span className="ml-1.5 text-slate-500">× {item.quantity} {item.unit || ''}</span>
                  </span>
                  <span className="font-semibold tabular-nums text-ink">{formatPeso(item.lineTotal)}</span>
                </li>
              ))}
            </ul>
          </div>
        )}

        {order.notes && (
          <div className="mt-4">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">Notes</p>
            <p className="mt-1 whitespace-pre-wrap text-sm leading-6 text-slate-600">{order.notes}</p>
          </div>
        )}

        <div className="mt-5 rounded-2xl border border-line/70 bg-slate-50/60 p-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex min-w-0 flex-wrap items-center gap-2">
              <PaymentBadge status={order.paymentStatus} />
              <span className="text-sm font-semibold text-ink">{paymentLine(order, invoice, paid, pending)}</span>
            </div>
            <p className="text-sm font-semibold text-ink">
              {paid ? `Paid ${formatPaidAt(paidAt)}` : `Amount due ${formatPeso(total)}`}
            </p>
          </div>
          <dl className="mt-3 grid gap-2 text-xs text-slate-600 sm:grid-cols-2">
            <div className="flex flex-wrap items-center gap-1.5">
              <dt className="font-semibold text-slate-500">Chosen method</dt>
              <dd>{chosenMethodLabel(preference)}</dd>
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              <dt className="font-semibold text-slate-500">Timing</dt>
              <dd>{formatPaymentTiming(timing)}</dd>
            </div>
            {paid && order.paidByName && (
              <div className="flex flex-wrap items-center gap-1.5">
                <dt className="font-semibold text-slate-500">Recorded by</dt>
                <dd>{order.paidByName}</dd>
              </div>
            )}
          </dl>
          {paymentActions && <div className="mt-3 flex flex-wrap items-center gap-2">{paymentActions}</div>}
          {rating}
        </div>

        {editing && editForm && <div className="mt-5 border-t border-line/70 pt-5">{editForm}</div>}
      </section>

      {showHistory && (
        <>
          <Divider />
          <section aria-label="Edit history">
            <h3 className="card-title">Edit history</h3>
            <ul className="mt-3 divide-y divide-line/70">
              {audit.map((entry, index) => (
                <li key={entry.id || index} className="py-3 text-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-semibold text-ink">{entry.action === 'DELETE' ? 'Order deleted' : 'Order edited'}</span>
                    <span className="text-xs text-slate-500">{entry.changedByName || 'Staff'}{entry.changedAt ? ` · ${formatDateTime(entry.changedAt)}` : ''}</span>
                  </div>
                  {entry.reason && <p className="mt-1 text-xs text-slate-600">Reason: {entry.reason}</p>}
                  {(entry.changes || []).length > 0 && (
                    <ul className="mt-2 space-y-1 text-xs leading-5 text-slate-600">
                      {entry.changes.map((change, changeIndex) => (
                        <li key={`${change.field}-${changeIndex}`}>
                          <span className="font-semibold text-slate-700">{change.field}</span>: {change.previousValue || '—'} <span className="text-slate-400">→</span> {change.newValue || '—'}
                        </li>
                      ))}
                    </ul>
                  )}
                </li>
              ))}
            </ul>
          </section>
        </>
      )}

      {showPriceLog && (
        <>
          <Divider />
          <section aria-label="Price log">
            <h3 className="card-title">Price log</h3>
            <ul className="mt-3 divide-y divide-line/70">
              {priceLog.map((entry, index) => (
                <li key={entry.id || index} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm">
                  <span className="font-medium text-ink">{formatPeso(entry.previousPrice)} <span className="text-slate-400">→</span> {formatPeso(entry.newPrice)}</span>
                  <span className="text-xs text-slate-500">{entry.changedByName || 'Staff'}{entry.changedAt ? ` · ${formatDateTime(entry.changedAt)}` : ''}</span>
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
    </section>
  );
}

export function OrderDetailInvoiceCard({ invoice, order, customerView = false, claimedAt = null }) {
  if (!invoice) return null;
  return (
    <div id="invoice-print-area" className="invoice-print-area">
      <InvoiceSection invoice={invoice} order={order} customerView={customerView} claimedAt={claimedAt} />
    </div>
  );
}
