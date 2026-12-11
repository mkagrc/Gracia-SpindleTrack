import { Loader2 } from 'lucide-react';

export function PayPalMark() {
  return (
    <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true" focusable="false">
      <path fill="currentColor" d="M8.2 4h5.1c3.2 0 5.2 1.7 4.7 4.6-.5 3.1-2.8 4.6-6 4.6h-2.1l-.8 5H5.4L8.2 4Zm2.5 2.1-.7 4.8h1.7c1.8 0 2.9-.8 3.2-2.4.2-1.5-.6-2.4-2.2-2.4h-2Z" />
      <path fill="currentColor" d="M16.7 7.2h1.9c2.4 0 3.8 1.3 3.4 3.5-.4 2.4-2.1 3.5-4.5 3.5h-1.5l-.6 3.8h-2.8l2.1-10.8h2Zm.4 2-.4 2.9h1.2c1.2 0 1.9-.5 2.1-1.5.1-.9-.4-1.4-1.4-1.4h-1.5Z" opacity=".75" />
    </svg>
  );
}

export default function PayPalButton({ onClick, loading = false, disabled = false }) {
  return (
    <button
      type="button"
      className="customer-paypal-button"
      onClick={onClick}
      disabled={disabled || loading}
      aria-busy={loading}
    >
      {loading ? <Loader2 size={15} className="customer-paypal-spinner" aria-hidden="true" /> : <PayPalMark />}
      {loading ? 'Redirecting…' : 'Pay with PayPal'}
    </button>
  );
}
