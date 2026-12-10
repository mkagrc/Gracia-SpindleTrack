import test from 'node:test';
import assert from 'node:assert/strict';
import { isInteractiveRowTarget, isRowOpenKey, shouldOpenRowFromEvent } from './clickableRow.js';

test('only Enter activates a clickable order row', () => {
  assert.equal(isRowOpenKey('Enter'), true);
  assert.equal(isRowOpenKey(' '), false);
  assert.equal(isRowOpenKey('Escape'), false);
  assert.equal(isRowOpenKey(undefined), false);
});

test('clicks on real controls inside the row do not open the order', () => {
  const button = { closest: (selector) => (selector.includes('button') ? {} : null) };
  const plainCell = { closest: () => null };
  assert.equal(isInteractiveRowTarget(button), true);
  assert.equal(isInteractiveRowTarget(plainCell), false);
  assert.equal(isInteractiveRowTarget(null), false);
  assert.equal(shouldOpenRowFromEvent({ target: button }), false);
  assert.equal(shouldOpenRowFromEvent({ target: plainCell }), true);
});

test('row activation is safe without a DOM target', () => {
  assert.equal(shouldOpenRowFromEvent(undefined), true);
  assert.equal(shouldOpenRowFromEvent({}), true);
});
