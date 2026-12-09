export const PAYMENT_SYNC_INTERVAL_MS = 4000;
export const PAYMENT_SYNC_MAX_DELAY_MS = 30000;
export const PAYMENT_SYNC_MAX_DURATION_MS = 15 * 60 * 1000;

export function shouldPollPayment(order) {
  if (!order || order.paymentStatus !== 'PENDING') return false;
  const method = order.paymentMethod || null;
  if (method === 'PAYMONGO') return false;
  if (method && method !== 'PAYPAL' && method !== 'ONLINE') return false;
  return Boolean(order.paypalOrderId || order.paymentLinkId);
}

export function nextPollDelay(failures = 0) {
  const count = Number.isInteger(failures) && failures > 0 ? failures : 0;
  if (count === 0) return PAYMENT_SYNC_INTERVAL_MS;
  return Math.min(PAYMENT_SYNC_INTERVAL_MS * 2 ** count, PAYMENT_SYNC_MAX_DELAY_MS);
}
