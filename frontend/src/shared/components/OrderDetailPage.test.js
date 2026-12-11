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
      if (/shared[\\/]services[\\/]firebase\.js$/.test(id.replace(/\?.*$/, ''))) {
        return 'export const firebaseConfigReady = false; export const firebaseApp = {}; export const auth = { currentUser: null }; export const databaseUrl = ""; export const database = null; export const googleProvider = { setCustomParameters() {} }; export default {};';
      }
      return null;
    },
  };
}

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../..', import.meta.url)),
  plugins: [stubModules(), react()],
  appType: 'custom',
  logLevel: 'silent',
  server: { middlewareMode: true, fs: { strict: false } },
});
const { OrderDetailPage } = await vite.ssrLoadModule('/src/shared/components/OrdersPages.jsx');
const { default: api } = await vite.ssrLoadModule('/src/shared/services/api.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const LINK = 'https://www.sandbox.paypal.com/checkoutnow?token=ABC123';

const ORDER = {
  id: 'order-1',
  orderCode: 'O-000123',
  stage: 'READY',
  paymentStatus: 'UNPAID',
  paymentMethodPreference: null,
  paymentTiming: 'PAY_AT_CLAIM',
  paymentLinkUrl: null,
  customerName: 'Sample Customer',
  mobile: '09171234567',
  customerUserId: 'customer-1',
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
  api.get = async () => ({ data: { order, history: [], audit: [] } });
  api.post = async () => ({ data: {} });
  root = createRoot(container);
  await act(async () => {
    root.render(React.createElement(
      MemoryRouter,
      { initialEntries: [`/staff/orders/${order.id}`] },
      React.createElement(Routes, null, React.createElement(Route, { path: '/staff/orders/:orderId', element: React.createElement(OrderDetailPage) })),
    ));
  });
  t.after(async () => {
    await act(async () => { root.unmount(); });
    root = null;
  });
}

const text = () => container.textContent;
const buttonByText = (label) => [...container.querySelectorAll('button')].find((button) => button.textContent.trim() === label);

test('the staff order detail no longer offers a Share PayPal payment link', async (t) => {
  await mount(t, ORDER);

  assert.doesNotMatch(text(), /Share PayPal payment link/);
  assert.equal(buttonByText('Share PayPal payment link'), undefined);
  assert.doesNotMatch(text(), /Share this link or QR code/);
});

test('staff keeps cash actions and payment is still required before claim', async (t) => {
  await mount(t, ORDER);

  assert.ok(buttonByText('Record cash payment'), 'cash payment action stays');
  const claim = buttonByText('Payment required before claim');
  assert.ok(claim, 'unpaid READY orders block claiming');
  assert.equal(claim.disabled, true);
});

test('an older pending shared link keeps only the cancel and copy actions', async (t) => {
  await mount(t, { ...ORDER, paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK });

  assert.ok(buttonByText('Cancel pending payment'), 'legacy pending link can still be cancelled');
  assert.ok(buttonByText('Copy link'));
  assert.ok(buttonByText('Record cash payment instead'));
  assert.match(text(), /Customer PayPal link/);
  assert.doesNotMatch(text(), /Share PayPal payment link/);
});
