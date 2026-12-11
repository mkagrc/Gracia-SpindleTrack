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
  paymentLinkUrl: null,
};

function render(order) {
  return renderToStaticMarkup(React.createElement(
    MemoryRouter,
    null,
    React.createElement(LatestOrderCard, { order, onPay: () => {} }),
  ));
}

test('a pending order with a shared link shows the PayPal button', () => {
  const markup = render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: LINK });
  assert.match(markup, /customer-paypal-button/);
  assert.match(markup, /Pay with PayPal/);
});

test('an unpaid order without a link keeps the existing PayPal button', () => {
  const markup = render(ORDER);
  assert.match(markup, /Pay with PayPal/);
});

test('a pending order without a usable link hides the button', () => {
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: null }), /Pay with PayPal/);
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: 'javascript:alert(1)' }), /Pay with PayPal/);
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PENDING', paymentMethod: 'PAYMONGO', paymentLinkUrl: LINK }), /Pay with PayPal/);
});

test('the button disappears once the order is paid, cancelled, or claimed', () => {
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PAID', paymentLinkUrl: LINK }), /Pay with PayPal/);
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: LINK, status: 'CANCELLED' }), /Pay with PayPal/);
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'PENDING', paymentLinkUrl: LINK, status: 'CLAIMED' }), /Pay with PayPal/);
  assert.doesNotMatch(render({ ...ORDER, paymentStatus: 'CANCELLED', paymentLinkUrl: LINK }), /Pay with PayPal/);
});
