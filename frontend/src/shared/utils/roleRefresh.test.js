import assert from 'node:assert/strict';
import test from 'node:test';
import { invitationIdsRemoved, roleRefreshNotificationIds } from './roleRefresh.js';

test('an unread shop approval notification refreshes a customer session', () => {
  const items = [
    { id: 'n1', link: '/customer/orders', read: false },
    { id: 'n2', link: '/owner', read: false },
    { id: 'n3', link: '/owner', read: true },
  ];
  assert.deepEqual(roleRefreshNotificationIds(items, 'CUSTOMER'), ['n2']);
});

test('notifications never refresh non-customer sessions or invalid payloads', () => {
  assert.deepEqual(roleRefreshNotificationIds([{ id: 'n1', link: '/owner', read: false }], 'OWNER'), []);
  assert.deepEqual(roleRefreshNotificationIds([{ id: 'n1', link: '/staff', read: false }], 'CUSTOMER'), []);
  assert.deepEqual(roleRefreshNotificationIds(null, 'CUSTOMER'), []);
});

test('a disappearing pending invitation marks the list as changed', () => {
  assert.equal(invitationIdsRemoved(['a', 'b'], ['b']), true);
  assert.equal(invitationIdsRemoved(['a'], []), true);
});

test('an unchanged list, a first load, or a new invitation is not a change', () => {
  assert.equal(invitationIdsRemoved(['a', 'b'], ['a', 'b']), false);
  assert.equal(invitationIdsRemoved(null, ['a']), false);
  assert.equal(invitationIdsRemoved(['a'], ['a', 'b']), false);
});
