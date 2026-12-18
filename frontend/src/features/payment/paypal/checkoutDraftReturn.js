export const CUSTOMER_ORDERS_PATH = '/customer/orders';

export function draftOrdersHref(orderId) {
  const id = orderId == null ? '' : String(orderId).trim();
  return id ? `${CUSTOMER_ORDERS_PATH}/${encodeURIComponent(id)}` : CUSTOMER_ORDERS_PATH;
}

export function draftHasFinalOrder(draft) {
  return Boolean(draft && String(draft.orderId || '').trim());
}
