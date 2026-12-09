import assert from 'node:assert/strict';
import test from 'node:test';
import {
  PAYMENT_SYNC_INTERVAL_MS,
  PAYMENT_SYNC_MAX_DELAY_MS,
  PAYMENT_SYNC_MAX_DURATION_MS,
  nextPollDelay,
  shouldPollPayment,
} from './paymentSync.js';

test('shouldPollPayment is true only for pending PayPal orders with a PayPal reference', () => {
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paypalOrderId: 'PP-1' }), true);
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkId: 'PP-1' }), true);
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'ONLINE', paypalOrderId: 'PP-1' }), true);
});

test('shouldPollPayment ignores paid, unpaid, cash, PayMongo, and reference-less orders', () => {
  assert.equal(shouldPollPayment(null), false);
  assert.equal(shouldPollPayment({}), false);
  assert.equal(shouldPollPayment({ paymentStatus: 'PAID', paymentMethod: 'PAYPAL', paypalOrderId: 'PP-1' }), false);
  assert.equal(shouldPollPayment({ paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', paypalOrderId: 'PP-1' }), false);
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'CASH', paypalOrderId: 'PP-1' }), false);
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'PAYMONGO', paymentLinkId: 'PM-1' }), false);
  assert.equal(shouldPollPayment({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL' }), false);
});

test('nextPollDelay polls every four seconds before failures and backs off exponentially', () => {
  assert.equal(PAYMENT_SYNC_INTERVAL_MS, 4000);
  assert.equal(nextPollDelay(0), 4000);
  assert.equal(nextPollDelay(), 4000);
  assert.equal(nextPollDelay(-1), 4000);
  assert.equal(nextPollDelay(1), 8000);
  assert.equal(nextPollDelay(2), 16000);
  assert.equal(nextPollDelay(3), PAYMENT_SYNC_MAX_DELAY_MS);
  assert.equal(nextPollDelay(10), PAYMENT_SYNC_MAX_DELAY_MS);
});

test('payment sync gives up after about fifteen minutes', () => {
  assert.equal(PAYMENT_SYNC_MAX_DURATION_MS, 15 * 60 * 1000);
});
