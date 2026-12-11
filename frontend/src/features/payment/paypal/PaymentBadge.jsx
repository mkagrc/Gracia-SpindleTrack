import { Check } from 'lucide-react';

export default function PaymentBadge({ status = 'UNPAID' }) {
  const paid = status === 'PAID';
  const pending = status === 'PENDING';
  return (
    <span role="status" className={`customer-payment-badge ${paid ? 'is-paid' : pending ? 'is-pending' : 'is-unpaid'}`}>
      {paid && <Check size={12} strokeWidth={3} aria-hidden="true" />}
      {paid ? 'Paid' : pending ? 'Payment pending' : 'Unpaid'}
    </span>
  );
}
