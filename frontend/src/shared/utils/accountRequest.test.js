import test from 'node:test';
import assert from 'node:assert/strict';
import {
  RECENT_LOGIN_WINDOW_MS,
  accountRequestMessage,
  isRecentLogin,
  requestStatusLabel,
  requestTypeLabel,
} from './accountRequest.js';

test('labels account deletion requests and statuses', () => {
  assert.equal(requestTypeLabel('DELETE'), 'Account deletion');
  assert.equal(requestTypeLabel('OTHER'), 'Account request');
  assert.equal(requestStatusLabel('PENDING'), 'Awaiting review');
  assert.equal(requestStatusLabel('APPROVED'), 'Approved');
});

test('isRecentLogin accepts sign-ins inside the ten minute window', () => {
  const now = Date.parse('2026-01-01T12:00:00Z');
  assert.equal(isRecentLogin('2026-01-01T12:00:00Z', now), true);
  assert.equal(isRecentLogin('2026-01-01T11:55:00Z', now), true);
  assert.equal(isRecentLogin('2026-01-01T11:49:59Z', now), false);
  assert.equal(isRecentLogin('', now), false);
  assert.equal(isRecentLogin('not a date', now), false);
  assert.equal(isRecentLogin('2026-01-01T12:30:00Z', now), false);
  assert.equal(RECENT_LOGIN_WINDOW_MS, 10 * 60 * 1000);
});

test('deletion copy warns that the account cannot be restored', () => {
  assert.match(accountRequestMessage(), /permanently deleted/);
  assert.match(accountRequestMessage(), /cannot be undone/);
});
