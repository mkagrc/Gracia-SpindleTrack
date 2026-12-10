import test from 'node:test';
import assert from 'node:assert/strict';
import { initialsFor } from './initialsAvatar.js';

test('uses the first and last name letters', () => {
  assert.equal(initialsFor('Maria Clara Santos', ''), 'MS');
  assert.equal(initialsFor('  juan   dela cruz ', ''), 'JC');
});

test('uses the first two letters when only one word is available', () => {
  assert.equal(initialsFor('Ana', ''), 'AN');
  assert.equal(initialsFor('', 'deleted@example.com'), 'DE');
});

test('falls back to a default initial for blank names', () => {
  assert.equal(initialsFor('', ''), 'AC');
  assert.equal(initialsFor(null, undefined), 'AC');
});
