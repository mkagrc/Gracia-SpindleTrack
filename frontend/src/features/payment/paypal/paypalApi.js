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
