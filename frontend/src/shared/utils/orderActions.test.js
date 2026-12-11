import assert from 'node:assert/strict';
import test from 'node:test';
import {
  buildDeleteOrderPayload,
  buildUpdateOrderPayload,
  deleteOrderMessage,
  orderActionAvailability,
  orderLockReason,
} from './orderActions.js';

test('edit and delete are allowed only while the order is unpaid and not claimed', () => {
  assert.deepEqual(orderActionAvailability({ stage: 'RECEIVED', paymentStatus: 'UNPAID' }), {
    canEdit: true, canDelete: true, lockReason: '',
  });
  assert.equal(orderActionAvailability({ stage: 'READY', paymentStatus: 'UNPAID' }).canDelete, true);
  assert.equal(orderLockReason({ stage: 'CLAIMED', paymentStatus: 'PAID' }), 'Claimed orders cannot be edited or deleted.');
  assert.match(orderLockReason({ stage: 'RECEIVED', paymentStatus: 'PAID' }), /Paid orders/);
  assert.match(orderLockReason({ stage: 'RECEIVED', paymentStatus: 'PENDING' }), /PayPal payment in progress/);
  assert.match(orderLockReason({ stage: 'RECEIVED', paymentStatus: 'UNPAID', deletedAt: '2026-12-01' }), /deleted/);
  assert.equal(orderActionAvailability(null).canEdit, false);
  const locked = orderActionAvailability({ stage: 'RECEIVED', paymentStatus: 'PENDING' });
  assert.equal(locked.canEdit, false);
  assert.equal(locked.canDelete, false);
  assert.notEqual(locked.lockReason, '');
});

test('delete payload keeps an optional trimmed reason and omits it when blank', () => {
  assert.deepEqual(buildDeleteOrderPayload('  Duplicate entry  '), { reason: 'Duplicate entry' });
  assert.deepEqual(buildDeleteOrderPayload('   '), {});
  assert.deepEqual(buildDeleteOrderPayload(undefined), {});
  assert.equal(buildDeleteOrderPayload('x'.repeat(400)).reason.length, 300);
});

test('update payload never trusts client totals and keeps catalog-selected fields only', () => {
  const payload = buildUpdateOrderPayload({
    customerName: '  New Name  ', mobile: ' 0917 111 2222 ', serviceId: 'svc-1', quantity: '3.00',
    actualWeightKg: '', addOns: [{ addOnId: 'addon-1', quantity: '2' }], notes: '  edited  ',
    totalPrice: 1, total: 1, pricePerUnit: 999,
  });
  assert.deepEqual(payload, {
    customerName: 'New Name', mobile: '0917 111 2222', serviceId: 'svc-1', quantity: 3,
    addOns: [{ addOnId: 'addon-1', quantity: 2 }], notes: 'edited',
  });
  assert.equal(payload.totalPrice, undefined);
  assert.equal(payload.total, undefined);
  assert.equal(payload.pricePerUnit, undefined);
  assert.equal(buildUpdateOrderPayload({ serviceId: 'svc-1', quantity: '1', actualWeightKg: '2.5' }).actualWeightKg, 2.5);
});

test('delete confirmation message names the order and explains the soft delete', () => {
  const message = deleteOrderMessage({ orderCode: 'O-000123' });
  assert.match(message, /O-000123/);
  assert.match(message, /payment and history records are kept/);
  assert.match(message, /cannot be undone/);
});
