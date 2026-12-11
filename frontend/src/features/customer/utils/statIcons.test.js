import assert from 'node:assert/strict';
import test from 'node:test';
import { ACTIVE_ORDERS_ICON, READY_FOR_PICKUP_ICON } from './statIcons.js';

test('the active orders and ready for pickup stat cards use different icons', () => {
  assert.notEqual(ACTIVE_ORDERS_ICON, READY_FOR_PICKUP_ICON);
  assert.equal(ACTIVE_ORDERS_ICON.displayName, 'Shirt');
  assert.equal(READY_FOR_PICKUP_ICON.displayName, 'ShoppingBag');
});