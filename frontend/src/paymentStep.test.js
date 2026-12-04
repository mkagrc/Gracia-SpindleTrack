import assert from 'node:assert/strict';
import test from 'node:test';
import { validatePaymentStep } from './paymentStep.js';

test('payment step rejects an empty, undefined, or null method', () => {
  for (const value of ['', '   ', undefined, null]) {
    const result = validatePaymentStep(value);
    assert.equal(result.valid, false);
    assert.equal(result.message, 'Choose a payment method: Cash or Online payment.');
  }
});

test('payment step accepts cash regardless of case', () => {
  assert.deepEqual(validatePaymentStep('cash'), { valid: true, message: '' });
  assert.deepEqual(validatePaymentStep('CASH'), { valid: true, message: '' });
});

test('payment step accepts online payment', () => {
  assert.deepEqual(validatePaymentStep('ONLINE'), { valid: true, message: '' });
  assert.deepEqual(validatePaymentStep(' online '), { valid: true, message: '' });
});

test('payment step rejects an unknown method', () => {
  const result = validatePaymentStep('PAYPAL');
  assert.equal(result.valid, false);
  assert.equal(result.message, 'Choose a payment method: Cash or Online payment.');
});
