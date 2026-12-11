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

test('a subscription permission error is reported so the view can warn once', () => {
  const errors = [];
  const errorHandlers = [];
  subscribeOrderStatuses({
    database: { name: 'db' },
    orderIds: ['order-1'],
    ref: (database, path) => ({ database, path }),
    subscribe: (node, callback, onError) => {
      errorHandlers.push(onError);
      return () => {};
    },
    onError: (orderId, error) => errors.push([orderId, error.code]),
  });

  errorHandlers[0]({ code: 'PERMISSION_DENIED' });
  assert.deepEqual(errors, [['order-1', 'PERMISSION_DENIED']]);
});

test('a live stage change updates the customer-visible rows immediately', () => {
  const listeners = new Map();
  const stages = {};
  subscribeOrderStatuses({
    database: { name: 'db' },
    orderIds: ['order-1', 'order-2'],
    ref: (database, path) => ({ database, path }),
    subscribe: (node, callback) => {
      listeners.set(node.path, callback);
      return () => {};
    },
    onStage: (orderId, stage) => { if (stage) stages[orderId] = stage; },
  });
  const apiRows = [
    { id: 'order-1', stage: 'WASHING', total: 120 },
    { id: 'order-2', stage: 'FOLDING', total: 80 },
  ];

  listeners.get('orderStatus/order-1')({ val: () => ({ stage: 'READY' }) });
  const customerRows = applyLiveStages(apiRows, stages);
  assert.equal(customerRows[0].stage, 'READY');
  assert.equal(customerRows[0].total, 120);
  assert.equal(customerRows[1].stage, 'FOLDING');
  assert.equal(apiRows[0].stage, 'WASHING');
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
