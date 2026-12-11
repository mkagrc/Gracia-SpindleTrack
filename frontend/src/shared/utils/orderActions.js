const LOCK_MESSAGES = {
  CLAIMED: 'Claimed orders cannot be edited or deleted.',
  PENDING: 'This order has a PayPal payment in progress. Cancel the payment link before editing or deleting it.',
  PAID: 'Paid orders cannot be edited or deleted.',
};

export function orderLockReason(order) {
  if (!order) return 'Order actions are unavailable.';
  if (order.deletedAt) return 'This order was deleted.';
  if (order.stage === 'CLAIMED') return LOCK_MESSAGES.CLAIMED;
  const status = order.paymentStatus || 'UNPAID';
  if (status === 'PENDING') return LOCK_MESSAGES.PENDING;
  if (status === 'PAID') return LOCK_MESSAGES.PAID;
  return '';
}

export function orderActionAvailability(order) {
  const lockReason = orderLockReason(order);
  return { canEdit: !lockReason, canDelete: !lockReason, lockReason };
}

export function deleteOrderMessage(order) {
  const code = order?.orderCode || 'this order';
  return `Order ${code} will be hidden from staff, owner, customer lists and reports. Its payment and history records are kept. This cannot be undone.`;
}

export function buildDeleteOrderPayload(reason) {
  const trimmed = typeof reason === 'string' ? reason.trim() : '';
  return trimmed ? { reason: trimmed.slice(0, 300) } : {};
}

export function buildUpdateOrderPayload(fields = {}) {
  const actualWeight = fields.actualWeightKg === '' || fields.actualWeightKg == null ? null : Number(fields.actualWeightKg);
  return {
    customerName: String(fields.customerName || '').trim(),
    mobile: String(fields.mobile || '').trim(),
    serviceId: fields.serviceId || '',
    quantity: Number(fields.quantity),
    ...(actualWeight != null && Number.isFinite(actualWeight) ? { actualWeightKg: actualWeight } : {}),
    addOns: Array.isArray(fields.addOns) ? fields.addOns.map((row) => ({ addOnId: row.addOnId, quantity: Number(row.quantity) })) : [],
    notes: String(fields.notes || '').trim(),
  };
}
