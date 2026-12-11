import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ORDER_STATUS_NODE,
  applyLiveStages,
  liveStageOrApi,
  orderStatusNodePath,
  subscribeOrderStatuses,
} from './orderStatusRealtime.js';

test('the node path is always a single orderStatus child', () => {
  assert.equal(ORDER_STATUS_NODE, 'orderStatus');
  assert.equal(orderStatusNodePath('order-1'), 'orderStatus/order-1');
  assert.equal(orderStatusNodePath('  '), '');
  assert.equal(orderStatusNodePath(null), '');
});

test('one listener is attached per visible order id and cleanup unsubscribes all', () => {
  const listeners = new Map();
  const unsubscribed = [];
  const events = [];
  const stop = subscribeOrderStatuses({
    database: { name: 'db' },
    orderIds: ['order-1', 'order-1', 'order-2', '', null],
    ref: (database, path) => ({ database, path }),
    subscribe: (node, callback) => {
      listeners.set(node.path, callback);
      return () => unsubscribed.push(node.path);
    },
    onStage: (orderId, stage) => events.push([orderId, stage]),
  });

  assert.deepEqual([...listeners.keys()], ['orderStatus/order-1', 'orderStatus/order-2']);

  listeners.get('orderStatus/order-1')({ val: () => ({ stage: 'WASHING', status: 'UNPAID' }) });
  listeners.get('orderStatus/order-2')({ val: () => ({ stage: 'READY' }) });
  listeners.get('orderStatus/order-1')({ val: () => null });
  assert.deepEqual(events, [['order-1', 'WASHING'], ['order-2', 'READY'], ['order-1', null]]);

  stop();
  assert.deepEqual(unsubscribed, ['orderStatus/order-1', 'orderStatus/order-2']);
});

test('no database or listener functions means no subscriptions and a safe cleanup', () => {
  let calls = 0;
  const cleanup = subscribeOrderStatuses({
    orderIds: ['order-1'],
    subscribe: () => { calls += 1; return () => {}; },
  });
  cleanup();
  assert.equal(calls, 0);
});

test('missing nodes fall back to the API stage while live stages win when present', () => {
  const order = { id: 'order-1', stage: 'RECEIVED' };
  assert.equal(liveStageOrApi(order, {}), 'RECEIVED');
  assert.equal(liveStageOrApi(order, { 'order-1': 'READY' }), 'READY');
  assert.equal(liveStageOrApi({ id: 'order-2', stage: 'WASHING' }, { 'order-1': 'READY' }), 'WASHING');
  assert.equal(liveStageOrApi(null, {}), null);
});

test('applying live stages copies the new stage without mutating API rows', () => {
  const rows = [
    { id: 'order-1', stage: 'RECEIVED' },
    { id: 'order-2', stage: 'WASHING' },
  ];
  const merged = applyLiveStages(rows, { 'order-1': 'READY' });
  assert.equal(merged[0].stage, 'READY');
  assert.equal(merged[1].stage, 'WASHING');
  assert.equal(rows[0].stage, 'RECEIVED');
  assert.equal(merged[1], rows[1]);
  assert.equal(applyLiveStages(rows, {}), rows);
  assert.deepEqual(applyLiveStages(null, { 'order-1': 'READY' }), []);
});
