import assert from 'node:assert/strict';
import test from 'node:test';
import { canPayWithPayPal, openPayPalLink, sharedPayPalLinkUrl, startPayPalPayment } from './paymentLink.js';

const LINK = 'https://www.sandbox.paypal.com/checkoutnow?token=ABC123';

test('the PayPal button shows only for a PayPal order that is unpaid and READY', () => {
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', stage: 'READY' }), true);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: null, paymentMethodPreference: 'ONLINE', stage: 'READY' }), true);
  assert.equal(canPayWithPayPal({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'READY' }), true);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethodPreference: 'ONLINE', status: 'READY' }), true);

  for (const stage of ['RECEIVED', 'WASHING', 'DRYING', 'FOLDING']) {
    assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', stage }), false, `${stage} hides the button`);
    assert.equal(canPayWithPayPal({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage }), false, `${stage} hides a pending link`);
  }
});

test('the PayPal button is hidden for cash, paid, claimed, cancelled, and PayMongo orders', () => {
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethodPreference: 'CASH', stage: 'READY' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: 'CASH', stage: 'READY' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'PAID', paymentMethod: 'PAYPAL', stage: 'READY' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'CLAIMED' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', stage: 'CANCELLED' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: 'PAYMONGO', stage: 'READY' }), false);
  assert.equal(canPayWithPayPal({ paymentStatus: 'UNPAID', paymentMethod: null, stage: 'READY' }), false);
  assert.equal(canPayWithPayPal(null), false);
});

test('a shared PayPal link is shown only for a pending, open, non-PayMongo order', () => {
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK }), LINK);
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: `  ${LINK}  ` }), LINK);
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'READY' }), LINK);
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: 'not-a-url' }), '');
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYMONGO', paymentLinkUrl: LINK }), '');
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PAID', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK }), '');
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK }), '');
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'CANCELLED' }), '');
  assert.equal(sharedPayPalLinkUrl({ paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'CLAIMED' }), '');
  assert.equal(sharedPayPalLinkUrl(null), '');
});

test('a pending order with a shared link opens that link and never creates a new order', async () => {
  const opened = [];
  let created = 0;
  const order = { id: 'order-1', paymentStatus: 'PENDING', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK, stage: 'READY' };

  const result = await startPayPalPayment({
    order,
    createOrder: async () => { created += 1; return {}; },
    openLink: (url) => { opened.push(url); return true; },
  });

  assert.deepEqual(result, { mode: 'link', url: LINK });
  assert.deepEqual(opened, [LINK]);
  assert.equal(created, 0);
});

test('an unpaid order without a link still creates a PayPal order', async () => {
  let created = null;
  const opened = [];
  const order = { id: 'order-1', paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', paymentLinkUrl: null, stage: 'READY' };

  const result = await startPayPalPayment({
    order,
    createOrder: async (target) => { created = target; return { approvalUrl: LINK }; },
    openLink: (url) => { opened.push(url); return true; },
  });

  assert.deepEqual(result, { mode: 'create', url: '', data: { approvalUrl: LINK } });
  assert.equal(created, order);
  assert.deepEqual(opened, []);
});

test('paid, cancelled, and claimed orders never open or create a checkout', async () => {
  let calls = 0;
  const createOrder = async () => { calls += 1; return {}; };
  const openLink = () => { calls += 1; return true; };

  for (const order of [
    { id: 'a', paymentStatus: 'PAID', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK },
    { id: 'b', paymentStatus: 'CANCELLED', paymentMethod: 'PAYPAL', paymentLinkUrl: LINK },
    { id: 'c', paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', paymentLinkUrl: null, stage: 'CLAIMED' },
    { id: 'd', paymentStatus: 'UNPAID', paymentMethod: 'PAYPAL', paymentLinkUrl: null, stage: 'CANCELLED' },
  ]) {
    const result = await startPayPalPayment({ order, createOrder, openLink });
    assert.deepEqual(result, { mode: 'none', url: '' });
  }
  assert.equal(calls, 0);
  assert.deepEqual(await startPayPalPayment({ order: null, createOrder, openLink }), { mode: 'none', url: '' });
  assert.equal(calls, 0);
});

test('openPayPalLink never touches a window that is not available', () => {
  assert.equal(openPayPalLink(''), false);
  assert.equal(openPayPalLink(LINK), false);
});
