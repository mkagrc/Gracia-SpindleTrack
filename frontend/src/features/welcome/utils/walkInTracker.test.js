import assert from 'node:assert/strict';
import test from 'node:test';
import {
  pickActiveShops,
  shouldPoll,
  walkInHeadline,
  walkInProgressPercent,
  walkInStepIndex,
  walkInStepTime,
} from './walkInTracker.js';

test('walk-in stages map to six-step tracker indexes', () => {
  assert.deepEqual(
    ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'].map(walkInStepIndex),
    [0, 1, 2, 3, 4, 5],
  );
  assert.equal(walkInStepIndex('UNKNOWN'), -1);
  assert.equal(walkInStepIndex(null), -1);
});

test('progress follows the real current step, so step 5 of 6 is 80 percent', () => {
  assert.equal(walkInProgressPercent('RECEIVED'), 0);
  assert.equal(walkInProgressPercent('WASHING'), 20);
  assert.equal(walkInProgressPercent('FOLDING'), 60);
  assert.equal(walkInProgressPercent('READY'), 80);
  assert.equal(walkInProgressPercent('CLAIMED'), 100);
  assert.equal(walkInProgressPercent('UNKNOWN'), 0);
});

test('polling runs only for a found, unclaimed order while the tab is visible', () => {
  assert.equal(shouldPoll(null, false), false);
  assert.equal(shouldPoll({ currentStage: 'WASHING' }, true), false);
  assert.equal(shouldPoll({ currentStage: 'CLAIMED' }, false), false);
  assert.equal(shouldPoll({ currentStage: 'CANCELLED' }, false), false);
  assert.equal(shouldPoll({ currentStage: 'READY' }, false), true);
});

test('headlines read as plain words for all six stages', () => {
  assert.equal(walkInHeadline('RECEIVED'), 'Pending');
  assert.equal(walkInHeadline('WASHING'), 'Washing');
  assert.equal(walkInHeadline('DRYING'), 'Drying');
  assert.equal(walkInHeadline('FOLDING'), 'Folding');
  assert.equal(walkInHeadline('READY'), 'Ready for pickup');
  assert.equal(walkInHeadline('CLAIMED'), 'Claimed');
});

test('active shop preview keeps up to three active, distinct shops', () => {
  const shops = [
    { shopId: 'a', name: 'Alpha Wash', municipality: 'Cebu City', active: true },
    { shopId: 'b', name: 'Beta Laundry', municipality: 'Mandaue' },
    { shopId: 'c', name: 'Off Shop', active: false },
    { shopId: 'b', name: 'Beta Laundry duplicate' },
    { shopId: 'd', name: 'Delta Clean' },
    { shopId: 'e', name: 'Echo Wash' },
    { shopId: 'f', name: '   ' },
  ];
  assert.deepEqual(pickActiveShops(shops).map((shop) => shop.shopId), ['a', 'b', 'd']);
});

test('active shop preview returns nothing when there are no real shops', () => {
  assert.deepEqual(pickActiveShops([]), []);
  assert.deepEqual(pickActiveShops(null), []);
  assert.deepEqual(pickActiveShops([{ name: 'Hidden', active: false }]), []);
});

test('step timestamps use a real date and fail closed on bad values', () => {
  assert.equal(walkInStepTime(''), '');
  assert.equal(walkInStepTime('not-a-date'), '');
  assert.match(walkInStepTime('2026-11-20T15:00:00Z'), /Nov 20/);
});
