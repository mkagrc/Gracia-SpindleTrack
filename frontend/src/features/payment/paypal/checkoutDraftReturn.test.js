import assert from 'node:assert/strict';
import test from 'node:test';
import { CUSTOMER_ORDERS_PATH, draftHasFinalOrder, draftOrdersHref } from './checkoutDraftReturn.js';

test('draft order links point at the finalized order and fall back to My orders', () => {
  assert.equal(draftOrdersHref('order-1'), '/customer/orders/order-1');
  assert.equal(draftOrdersHref('order/with space'), '/customer/orders/order%2Fwith%20space');
  assert.equal(draftOrdersHref(''), CUSTOMER_ORDERS_PATH);
  assert.equal(draftOrdersHref(null), CUSTOMER_ORDERS_PATH);
});

test('a draft only exposes a final order link once the backend stores the order id', () => {
  assert.equal(draftHasFinalOrder({ status: 'COMPLETED', orderId: 'order-1' }), true);
  assert.equal(draftHasFinalOrder({ status: 'PAID', orderId: 'order-1' }), true);
  assert.equal(draftHasFinalOrder({ status: 'PAID', orderId: '' }), false);
  assert.equal(draftHasFinalOrder({ status: 'PAID' }), false);
  assert.equal(draftHasFinalOrder(null), false);
});
