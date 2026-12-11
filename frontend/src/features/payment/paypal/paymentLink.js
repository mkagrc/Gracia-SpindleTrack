const CLOSED_STAGES = new Set(['CLAIMED', 'CANCELLED']);

/**
 * URL of the PayPal approval link a staff member shared for this order.
 * Only a PENDING PayPal link counts: paid or cancelled orders return ''.
 */
export function sharedPayPalLinkUrl(order) {
  if (!order || order.paymentStatus !== 'PENDING') return '';
  if (order.paymentMethod === 'PAYMONGO') return '';
  const stage = String(order.stage || order.currentStage || order.status || '').toUpperCase();
  if (CLOSED_STAGES.has(stage)) return '';
  const url = typeof order.paymentLinkUrl === 'string' ? order.paymentLinkUrl.trim() : '';
  return /^https?:\/\//i.test(url) ? url : '';
}

/** Opens the shared approval URL in the current tab. */
export function openPayPalLink(url) {
  if (!url || typeof window === 'undefined' || !window.location) return false;
  window.location.assign(url);
  return true;
}

/**
 * Single entry point for both PayPal actions: open the staff-shared link when
 * one exists, otherwise create a new PayPal order for an unpaid order.
 */
export async function startPayPalPayment({ order, createOrder, openLink = openPayPalLink }) {
  if (!order) return { mode: 'none', url: '' };
  const url = sharedPayPalLinkUrl(order);
  if (url) {
    openLink(url);
    return { mode: 'link', url };
  }
  if (order.paymentStatus === 'PAID' || order.paymentStatus === 'CANCELLED') return { mode: 'none', url: '' };
  const stage = String(order.stage || order.currentStage || order.status || '').toUpperCase();
  if (CLOSED_STAGES.has(stage)) return { mode: 'none', url: '' };
  const data = await createOrder(order);
  return { mode: 'create', url: '', data };
}
