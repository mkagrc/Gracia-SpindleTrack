import api from '@shared/services/api.js';

export async function createCustomerPayPalOrder(orderId, clientRequestId) {
  const { data } = await api.post(
    `/api/me/orders/${encodeURIComponent(orderId)}/payments/paypal-order`,
    { clientRequestId },
  );
  return data;
}

export async function captureCustomerPayPalOrder(orderId, paypalOrderId) {
  const { data } = await api.post(
    `/api/me/orders/${encodeURIComponent(orderId)}/payments/paypal-capture`,
    { paypalOrderId },
  );
  return data;
}

export async function createCheckoutDraftPayPalOrder(draftId, clientRequestId) {
  const { data } = await api.post(
    `/api/me/checkout-drafts/${encodeURIComponent(draftId)}/paypal-order`,
    { clientRequestId },
  );
  return data;
}

export async function captureCheckoutDraftPayPalOrder(draftId, paypalOrderId) {
  const { data } = await api.post(
    `/api/me/checkout-drafts/${encodeURIComponent(draftId)}/paypal-capture`,
    { paypalOrderId },
  );
  return data;
}

export async function syncCheckoutDraftPayment(draftId) {
  const { data } = await api.post(`/api/me/checkout-drafts/${encodeURIComponent(draftId)}/paypal-sync`);
  return data;
}
