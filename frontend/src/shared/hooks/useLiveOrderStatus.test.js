import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React, { act } from 'react';
import { JSDOM } from 'jsdom';
import react from '@vitejs/plugin-react';
import { createServer } from 'vite';
import { fileURLToPath } from 'node:url';

const dom = new JSDOM('<!doctype html><html><body><div id="root"></div></body></html>', { url: 'http://localhost/', pretendToBeVisual: true });
const { window } = dom;
globalThis.IS_REACT_ACT_ENVIRONMENT = true;
globalThis.window = window;
globalThis.document = window.document;
Object.defineProperty(globalThis, 'navigator', { value: window.navigator, configurable: true });
for (const key of ['HTMLElement', 'Element', 'Node', 'Event', 'MouseEvent', 'KeyboardEvent']) {
  globalThis[key] = window[key];
}
const { createRoot } = await import('react-dom/client');

const RTDB_VIRTUAL = '\0virtual:firebase-database';

function stubRealtimeModules() {
  return {
    name: 'stub-realtime-modules',
    enforce: 'pre',
    resolveId(id) {
      if (id === 'firebase/database') return RTDB_VIRTUAL;
      return null;
    },
    load(id) {
      if (id === RTDB_VIRTUAL) {
        return `export const ref = (database, path) => ({ database, path });
export const onValue = (node, callback, onError) => globalThis.__rtdb.subscribe(node, callback, onError);`;
      }
      if (/shared[\\/]services[\\/]firebase\.js$/.test(id.replace(/\?.*$/, ''))) {
        return 'export const database = { name: "test-db" }; export default {};';
      }
      return null;
    },
  };
}

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../..', import.meta.url)),
  plugins: [stubRealtimeModules(), react()],
  appType: 'custom',
  logLevel: 'silent',
  ssr: { noExternal: [/^firebase/] },
  server: { middlewareMode: true, fs: { strict: false } },
});
const { default: useLiveOrderStatus } = await vite.ssrLoadModule('/src/shared/hooks/useLiveOrderStatus.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const listeners = new Map();
const unsubscribed = [];
globalThis.__rtdb = {
  subscribe(node, callback, onError) {
    listeners.set(node.path, { callback, onError });
    return () => unsubscribed.push(node.path);
  },
};

let changes = [];

function Probe({ ids, enabled }) {
  const stages = useLiveOrderStatus(ids, {
    enabled,
    onChange: (orderId, entry) => { changes.push([orderId, entry]); },
  });
  return React.createElement('div', { id: 'stage' }, stages['order-1'] || '');
}

const container = document.getElementById('root');
let root = null;

async function mount(t, ids = ['order-1'], enabled = true) {
  changes = [];
  listeners.clear();
  unsubscribed.length = 0;
  root = createRoot(container);
  await act(async () => { root.render(React.createElement(Probe, { ids, enabled })); });
  t.after(async () => {
    if (root) {
      await act(async () => { root.unmount(); });
      root = null;
    }
  });
}

const handlerFor = (id) => listeners.get(`orderStatus/${id}`);

test('the first snapshot only seeds the live stage without a refresh', async (t) => {
  await mount(t);
  const handler = handlerFor('order-1');
  assert.ok(handler, 'one listener per visible order id');

  await act(async () => { handler.callback({ val: () => ({ stage: 'WASHING', status: 'UNPAID' }) }); });
  assert.equal(document.getElementById('stage').textContent, 'WASHING');
  assert.deepEqual(changes, []);
});

test('a stage change fires immediately and a payment change refreshes once after the debounce', async (t) => {
  await mount(t);
  const handler = handlerFor('order-1');

  await act(async () => { handler.callback({ val: () => ({ stage: 'WASHING', status: 'UNPAID' }) }); });
  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'UNPAID' }) }); });
  assert.equal(changes.length, 1);
  assert.equal(changes[0][0], 'order-1');
  assert.equal(changes[0][1].reason, 'stage');
  assert.equal(document.getElementById('stage').textContent, 'READY');

  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'PAID' }) }); });
  assert.equal(changes.length, 1, 'payment changes wait for the debounce window');

  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 1100));
  });
  assert.equal(changes.length, 2);
  assert.equal(changes[1][1].reason, 'payment');
  assert.equal(changes[1][1].status, 'PAID');
});

test('rapid payment status changes collapse into one refresh', async (t) => {
  await mount(t);
  const handler = handlerFor('order-1');

  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'UNPAID' }) }); });
  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'PENDING' }) }); });
  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'PAID' }) }); });

  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 1100));
  });
  assert.equal(changes.length, 1);
  assert.equal(changes[0][1].status, 'PAID');
});

test('unmounting unsubscribes and no further refreshes are attempted', async (t) => {
  await mount(t);
  const handler = handlerFor('order-1');
  await act(async () => { handler.callback({ val: () => ({ stage: 'WASHING', status: 'UNPAID' }) }); });
  await act(async () => { handler.callback({ val: () => ({ stage: 'READY', status: 'PENDING' }) }); });

  await act(async () => { root.unmount(); });
  root = null;
  assert.deepEqual(unsubscribed, ['orderStatus/order-1']);

  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 1100));
  });
  assert.deepEqual(changes.map(([, entry]) => entry.reason), ['stage'], 'the pending payment refresh is cancelled');
});

test('no ids or a disabled hook subscribe to nothing', async (t) => {
  await mount(t, []);
  assert.equal(listeners.size, 0);
  await act(async () => { root.unmount(); });
  root = null;

  await mount(t, ['order-1'], false);
  assert.equal(listeners.size, 0);
});
