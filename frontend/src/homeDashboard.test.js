import assert from 'node:assert/strict';
import test from 'node:test';
import {
  distinctServedMunicipalities,
  pickLatestOrder,
  stageHeadline,
  stageStepIndex,
  summarizeCounts,
} from './homeDashboard.js';

const order = (id, stage, createdAt) => ({ id, stage, createdAt });

test('pickLatestOrder prefers the newest unclaimed order', () => {
  const orders = [
    order('a', 'CLAIMED', '2026-01-05T00:00:00Z'),
    order('b', 'WASHING', '2026-01-04T00:00:00Z'),
    order('c', 'READY', '2026-01-06T00:00:00Z'),
  ];
  assert.equal(pickLatestOrder(orders).id, 'c');
});

test('pickLatestOrder falls back to the newest order when everything is claimed', () => {
  const orders = [
    order('a', 'CLAIMED', '2026-01-02T00:00:00Z'),
    order('b', 'CLAIMED', '2026-01-09T00:00:00Z'),
  ];
  assert.equal(pickLatestOrder(orders).id, 'b');
});

test('pickLatestOrder returns null for empty or invalid input', () => {
  assert.equal(pickLatestOrder([]), null);
  assert.equal(pickLatestOrder(null), null);
  assert.equal(pickLatestOrder([null, undefined]), null);
});

test('stageStepIndex maps each stage to its tracker position', () => {
  assert.deepEqual(
    ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'].map(stageStepIndex),
    [0, 1, 2, 3, 4, 5],
  );
  assert.equal(stageStepIndex('UNKNOWN'), -1);
});

test('stageHeadline uses plain words and the pickup phrase for Ready', () => {
  assert.equal(stageHeadline('RECEIVED'), 'Pending');
  assert.equal(stageHeadline('WASHING'), 'Washing');
  assert.equal(stageHeadline('DRYING'), 'Drying');
  assert.equal(stageHeadline('FOLDING'), 'Folding');
  assert.equal(stageHeadline('READY'), 'Ready for pickup');
  assert.equal(stageHeadline('CLAIMED'), 'Claimed');
});

test('summarizeCounts counts active and ready orders', () => {
  const orders = [order('a', 'READY'), order('b', 'WASHING'), order('c', 'CLAIMED'), order('d', 'READY')];
  assert.deepEqual(summarizeCounts(orders), { active: 3, ready: 2 });
  assert.deepEqual(summarizeCounts([]), { active: 0, ready: 0 });
  assert.deepEqual(summarizeCounts(null), { active: 0, ready: 0 });
});

test('distinctServedMunicipalities returns sorted distinct municipalities', () => {
  const shops = [
    { municipality: 'Cebu City' },
    { municipality: 'Mandaue' },
    { municipality: 'Cebu City' },
    { municipality: '  Lapu-Lapu  ' },
  ];
  assert.deepEqual(distinctServedMunicipalities(shops), ['Cebu City', 'Lapu-Lapu', 'Mandaue']);
});

test('distinctServedMunicipalities ignores inactive shops and empty values', () => {
  const shops = [
    { municipality: 'Cebu City' },
    { municipality: 'Talisay', active: false },
    { municipality: '' },
    { municipality: null },
    {},
  ];
  assert.equal(distinctServedMunicipalities(shops), null);
});

test('distinctServedMunicipalities requires at least two entries', () => {
  assert.equal(distinctServedMunicipalities([{ municipality: 'Cebu City' }]), null);
  assert.equal(distinctServedMunicipalities([]), null);
  assert.equal(distinctServedMunicipalities(undefined), null);
});
