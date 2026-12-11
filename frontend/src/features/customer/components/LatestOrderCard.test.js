import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import react from '@vitejs/plugin-react';
import { createServer } from 'vite';
import { fileURLToPath } from 'node:url';

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../../..', import.meta.url)),
  plugins: [react()],
  appType: 'custom',
  logLevel: 'silent',
  server: { middlewareMode: true, fs: { strict: false } },
});
const { default: LatestOrderCard } = await vite.ssrLoadModule('/src/features/customer/components/LatestOrderCard.jsx');
after(async () => vite.close());

const LINK = 'https://www.sandbox.paypal.com/checkoutnow?token=ABC123';

const ORDER = {
  id: 'order-1',
  code: 'O-000123',
  branchName: 'Main Branch',
  shopName: 'Sample Laundry',
  total: 120,
  status: 'READY',
  paymentStatus: 'UNPAID',
  paymentMethod: 'PAYPAL',
  paymentMethodPreference: 'ONLINE',
  paymentLinkUrl: null,
};

function render(order) {
  return renderToStaticMarkup(React.createElement(
    MemoryRouter,
    null,
    React.createElement(LatestOrderCard, { order, onPay: () => {} }),
  ));
}

const hasPayPal = (markup) => /customer-paypal-button/.test(markup);

test('the PayPal button shows for an unpaid PayPal order at READY', () => {
  assert.equal(hasPayPal(render(ORDER)), true);
  assert.equal(hasPayPal(render({ ...ORDER, paymentMethod: null, paymentMethodPreference: 'ONLINE' })), true);
});

test('the PayPal button hides before READY even when a payment is pending', () => {
  for (const status of ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING']) {
    assert.equal(hasPayPal(render({ ...ORDER, status })), false, `${status} hides the button`);
    assert.equal(hasPayPal(render({ ...ORDER, status, paymentStatus: 'PENDING', paymentLinkUrl: LINK })), false, `${status} hides a pending link`);
  }
});

test('an older pending link shows the button again at READY', () => {
  assert.equal(hasPayPal(render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: LINK })), true);
});

test('the button hides for cash, paid, claimed, cancelled, and PayMongo orders', () => {
  assert.equal(hasPayPal(render({ ...ORDER, paymentMethod: null, paymentMethodPreference: 'CASH' })), false);
  assert.equal(hasPayPal(render({ ...ORDER, paymentStatus: 'PAID' })), false);
  assert.equal(hasPayPal(render({ ...ORDER, status: 'CLAIMED', paymentStatus: 'PENDING', paymentLinkUrl: LINK })), false);
  assert.equal(hasPayPal(render({ ...ORDER, status: 'CANCELLED', paymentStatus: 'PENDING', paymentLinkUrl: LINK })), false);
  assert.equal(hasPayPal(render({ ...ORDER, paymentMethod: 'PAYMONGO', paymentLinkUrl: LINK })), false);
});
