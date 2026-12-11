import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React, { act } from 'react';
import { MemoryRouter } from 'react-router-dom';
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
globalThis.getComputedStyle = window.getComputedStyle.bind(window);
globalThis.requestAnimationFrame = window.requestAnimationFrame?.bind(window);
globalThis.cancelAnimationFrame = window.cancelAnimationFrame?.bind(window);
const { createRoot } = await import('react-dom/client');

function stubFirebase() {
  return {
    name: 'stub-firebase',
    enforce: 'pre',
    load(id) {
      if (/shared[\\/]services[\\/]firebase\.js$/.test(id.replace(/\?.*$/, ''))) {
        return 'export const firebaseConfigReady = false; export const firebaseApp = {}; export const auth = { currentUser: null }; export const databaseUrl = ""; export const database = null; export const googleProvider = { setCustomParameters() {} }; export default {};';
      }
      return null;
    },
  };
}

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../../..', import.meta.url)),
  plugins: [stubFirebase(), react()],
  appType: 'custom',
  logLevel: 'silent',
  server: { middlewareMode: true, fs: { strict: false } },
});
const { default: CustomerOrdersPage } = await vite.ssrLoadModule('/src/features/customer/pages/CustomerOrdersPage.jsx');
const { default: api } = await vite.ssrLoadModule('/src/shared/services/api.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const ORDER_READY = {
  id: 'order-1',
  orderCode: 'O-000101',
  stage: 'READY',
  paymentStatus: 'UNPAID',
  paymentMethod: 'PAYPAL',
  paymentMethodPreference: 'ONLINE',
  paymentLinkUrl: null,
  shopName: 'Sample Laundry',
  serviceName: 'Wash and fold',
  totalPrice: 120,
  createdAt: '2026-11-03T08:00:00Z',
};

const ORDER_WASHING = {
  id: 'order-2',
  orderCode: 'O-000102',
  stage: 'WASHING',
  paymentStatus: 'UNPAID',
  paymentMethod: null,
  paymentMethodPreference: null,
  shopName: 'Sample Laundry',
  serviceName: 'Wash and fold',
  totalPrice: 80,
  createdAt: '2026-11-02T08:00:00Z',
};

const ORDER_CLAIMED = {
  id: 'order-3',
  orderCode: 'O-000103',
  stage: 'CLAIMED',
  paymentStatus: 'PAID',
  paymentMethod: 'PAYPAL',
  shopName: 'Sample Laundry',
  serviceName: 'Wash and fold',
  totalPrice: 200,
  createdAt: '2026-11-01T08:00:00Z',
};

const ORDERS = [ORDER_READY, ORDER_WASHING, ORDER_CLAIMED];

let root = null;
const container = document.getElementById('root');

async function mount(t) {
  api.get = async (url) => {
    if (url === '/api/me/orders') return { data: { content: ORDERS, totalElements: ORDERS.length, totalPages: 1 } };
    if (/\/rating$/.test(url)) return { data: null };
    return { data: {} };
  };
  root = createRoot(container);
  await act(async () => {
    root.render(React.createElement(
      MemoryRouter,
      { initialEntries: ['/customer/dashboard'] },
      React.createElement(CustomerOrdersPage, { customerName: 'Sample Customer' }),
    ));
  });
  await act(async () => {});
  t.after(async () => {
    await act(async () => { root.unmount(); });
    root = null;
  });
}

test('My orders and Order history rows have no Pay with PayPal button', async (t) => {
  await mount(t);
  const tables = [...container.querySelectorAll('.customer-orders-table')];
  assert.equal(tables.length, 2, 'both order tables render');

  for (const table of tables) {
    assert.equal(table.querySelector('.customer-paypal-button'), null, 'rows never render the PayPal button');
    assert.doesNotMatch(table.textContent, /Pay with PayPal/);
  }

  const [myOrders, history] = tables;
  assert.match(myOrders.textContent, /O-000101/);
  assert.match(myOrders.textContent, /O-000102/);
  assert.match(myOrders.textContent, /₱120\.00/);
  assert.match(myOrders.textContent, /Unpaid/);
  assert.match(history.textContent, /O-000103/);
  assert.equal(myOrders.querySelectorAll('tbody tr').length, 2);
  assert.equal(history.querySelectorAll('tbody tr').length, 1);
});

test('the dashboard latest-order card still offers Pay with PayPal', async (t) => {
  await mount(t);
  const latest = container.querySelector('.latest-order-shell');
  assert.ok(latest, 'latest-order card renders');
  assert.ok(latest.querySelector('.customer-paypal-button'), 'latest-order card keeps its PayPal button');
});
