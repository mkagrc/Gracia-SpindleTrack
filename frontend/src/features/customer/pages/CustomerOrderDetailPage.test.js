import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React, { act } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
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

function stubModules() {
  return {
    name: 'stub-modules',
    enforce: 'pre',
    load(id) {
      const clean = id.replace(/\?.*$/, '');
      if (/shared[\\/]services[\\/]firebase\.js$/.test(clean)) {
        return 'export const firebaseConfigReady = false; export const firebaseApp = {}; export const auth = { currentUser: null }; export const databaseUrl = ""; export const database = null; export const googleProvider = { setCustomParameters() {} }; export default {};';
      }
      if (/shared[\\/]services[\\/]AuthContext\.jsx$/.test(clean)) {
        return 'export function useAuth() { return { session: null }; }';
      }
      return null;
    },
  };
}

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../../..', import.meta.url)),
  plugins: [stubModules(), react()],
  appType: 'custom',
  logLevel: 'silent',
  server: { middlewareMode: true, fs: { strict: false } },
});
const { default: CustomerOrderDetailPage } = await vite.ssrLoadModule('/src/features/customer/pages/CustomerOrderDetailPage.jsx');
const { default: api } = await vite.ssrLoadModule('/src/shared/services/api.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const ORDER = {
  id: 'order-1',
  orderCode: 'O-000123',
  stage: 'READY',
  paymentStatus: 'UNPAID',
  paymentMethod: 'PAYPAL',
  paymentMethodPreference: 'ONLINE',
  paymentTiming: 'PAY_AT_CLAIM',
  paymentLinkUrl: null,
  shopName: 'Sample Laundry',
  serviceName: 'Wash and fold',
  billingType: 'PER_KG',
  quantity: 2.5,
  quantityUnit: 'kg',
  unit: 'kg',
  totalPrice: 100,
  createdAt: '2026-11-01T08:00:00Z',
};

let root = null;
const container = document.getElementById('root');

async function mount(t, order) {
  if (root) {
    await act(async () => { root.unmount(); });
    root = null;
  }
  api.get = async (url) => {
    if (url === '/api/me/profile') return { data: {} };
    if (url === `/api/me/orders/${encodeURIComponent(order.id)}`) {
      return { data: { order, history: [], invoice: null } };
    }
    return { data: {} };
  };
  root = createRoot(container);
  await act(async () => {
    root.render(React.createElement(
      MemoryRouter,
      { initialEntries: [`/customer/orders/${order.id}`] },
      React.createElement(Routes, null, React.createElement(Route, { path: '/customer/orders/:orderId', element: React.createElement(CustomerOrderDetailPage) })),
    ));
  });
  await act(async () => {});
  t.after(async () => {
    if (!root) return;
    await act(async () => { root.unmount(); });
    root = null;
  });
}

const panel = () => container.querySelector('.order-payment-panel');
const payButton = () => container.querySelector('.paypal-primary-button');

test('the panel shows Pay with PayPal for an unpaid PayPal order at READY', async (t) => {
  await mount(t, ORDER);

  assert.ok(panel(), 'payment panel renders');
  assert.match(panel().textContent, /Amount due/);
  assert.match(panel().textContent, /Unpaid/);
  const button = payButton();
  assert.ok(button, 'Pay with PayPal sits inside the panel');
  assert.equal(panel().contains(button), true);
  assert.match(button.textContent, /Pay with PayPal/);
  assert.match(panel().textContent, /For updates about this order/);
});

test('the panel hides Pay with PayPal before READY, when paid, and for cash orders', async (t) => {
  await mount(t, { ...ORDER, stage: 'WASHING' });
  assert.equal(payButton(), null, 'hides before READY');

  await mount(t, { ...ORDER, paymentStatus: 'PAID' });
  assert.equal(payButton(), null, 'hides when paid');
  assert.match(panel().textContent, /Amount paid/);

  await mount(t, { ...ORDER, paymentMethod: null, paymentMethodPreference: 'CASH' });
  assert.equal(payButton(), null, 'hides for cash orders');
});
