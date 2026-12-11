import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ORDER_STATUS_NODE,
  applyLiveStages,
  createOrderStatusChangeTracker,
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

test('each snapshot reports both the stage and the payment status', () => {
  const listeners = new Map();
  const events = [];
  subscribeOrderStatuses({
    database: { name: 'db' },
    orderIds: ['order-1'],
    ref: (database, path) => ({ database, path }),
    subscribe: (node, callback) => {
      listeners.set(node.path, callback);
      return () => {};
    },
    onOrderStatus: (orderId, value) => events.push([orderId, value]),
  });

  listeners.get('orderStatus/order-1')({ val: () => ({ stage: 'WASHING', status: 'PENDING' }) });
  listeners.get('orderStatus/order-1')({ val: () => ({ stage: 'READY' }) });
  listeners.get('orderStatus/order-1')({ val: () => null });
  assert.deepEqual(events, [
    ['order-1', { stage: 'WASHING', status: 'PENDING' }],
    ['order-1', { stage: 'READY', status: null }],
    ['order-1', { stage: null, status: null }],
  ]);
});

function fakeTimers() {
  const timers = [];
  return {
    timers,
    setTimer: (callback, delay) => {
      const handle = { callback, delay, cleared: false };
      timers.push(handle);
      return handle;
    },
    clearTimer: (handle) => { handle.cleared = true; },
    run(handle) {
      if (!handle.cleared) handle.callback();
    },
  };
}

test('the change tracker seeds the first snapshot and fires immediately on a stage change', () => {
  const changes = [];
  const clock = fakeTimers();
  const tracker = createOrderStatusChangeTracker({
    onChange: (entry) => changes.push(entry),
    setTimer: clock.setTimer,
    clearTimer: clock.clearTimer,
  });

  tracker.observe('order-1', { stage: 'WASHING', status: 'UNPAID' });
  assert.deepEqual(changes, []);

  tracker.observe('order-1', { stage: 'READY', status: 'UNPAID' });
  assert.deepEqual(changes, [{ orderId: 'order-1', stage: 'READY', status: 'UNPAID', reason: 'stage' }]);
  assert.equal(clock.timers.length, 0);
});

test('a payment-status change refreshes once after the debounce delay', () => {
  const changes = [];
  const clock = fakeTimers();
  const tracker = createOrderStatusChangeTracker({
    onChange: (entry) => changes.push(entry),
    paymentDelay: 1000,
    setTimer: clock.setTimer,
    clearTimer: clock.clearTimer,
  });

  tracker.observe('order-1', { stage: 'READY', status: 'UNPAID' });
  tracker.observe('order-1', { stage: 'READY', status: 'PENDING' });
  tracker.observe('order-1', { stage: 'READY', status: 'PAID' });

  assert.deepEqual(changes, [], 'payment changes wait for the debounce window');
  assert.equal(clock.timers.length, 1, 'rapid payment changes share one timer');
  assert.equal(clock.timers[0].delay, 1000);

  clock.run(clock.timers[0]);
  assert.deepEqual(changes, [{ orderId: 'order-1', stage: 'READY', status: 'PAID', reason: 'payment' }]);
});

test('a stage change in the same snapshot wins and disposes pending refreshes', () => {
  const changes = [];
  const clock = fakeTimers();
  const tracker = createOrderStatusChangeTracker({
    onChange: (entry) => changes.push(entry),
    setTimer: clock.setTimer,
    clearTimer: clock.clearTimer,
  });

  tracker.observe('order-1', { stage: 'RECEIVED', status: 'UNPAID' });
  tracker.observe('order-1', { stage: 'READY', status: 'PAID' });
  assert.deepEqual(changes, [{ orderId: 'order-1', stage: 'READY', status: 'PAID', reason: 'stage' }]);
  assert.equal(clock.timers.length, 0, 'no payment refresh is queued when the stage already fired');

  tracker.observe('order-1', { stage: 'READY', status: 'PENDING' });
  assert.equal(clock.timers.length, 1);
  tracker.dispose();
  assert.equal(clock.timers[0].cleared, true);
  clock.run(clock.timers[0]);
  assert.equal(changes.length, 1, 'disposing cancels the pending refresh');
});

test('missing snapshots and a fresh tracker never fire', () => {
  const changes = [];
  const clock = fakeTimers();
  const tracker = createOrderStatusChangeTracker({
    onChange: (entry) => changes.push(entry),
    setTimer: clock.setTimer,
    clearTimer: clock.clearTimer,
  });
  tracker.observe('order-1', {});
  tracker.observe('order-1', null);
  assert.deepEqual(changes, []);
  assert.equal(clock.timers.length, 0);
});
