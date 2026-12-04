export const PAYMENT_METHODS = ['CASH', 'ONLINE'];

export function validatePaymentStep(paymentMethod) {
  const normalized = typeof paymentMethod === 'string' ? paymentMethod.trim().toUpperCase() : '';
  if (PAYMENT_METHODS.includes(normalized)) return { valid: true, message: '' };
  return { valid: false, message: 'Choose a payment method: Cash or Online payment.' };
}
