import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import react from '@vitejs/plugin-react';
import { createServer } from 'vite';
import { fileURLToPath } from 'node:url';

const vite = await createServer({
  configFile: fileURLToPath(new URL('../../../vite.config.js', import.meta.url)),
  root: fileURLToPath(new URL('../../..', import.meta.url)),
  plugins: [react()],
  appType: 'custom',
  logLevel: 'silent',
  server: { middlewareMode: true, fs: { strict: false } },
});
const {
  default: OrderDetailCard,
  OrderDetailInvoiceCard,
  canViewEditHistory,
  staffOrderControls,
} = await vite.ssrLoadModule('/src/shared/components/OrderDetailCard.jsx');
after(async () => vite.close());

const ORDER = {
  id: 'order-1',
  orderCode: 'O-000123',
  stage: 'READY',
  paymentStatus: 'UNPAID',
  paymentMethodPreference: 'ONLINE',
  paymentTiming: 'PAY_NOW',
  customerName: 'Sample Customer',
  mobile: '09171234567',
  customerUserId: 'customer-1',
  serviceName: 'Wash and fold',
  quantity: 2.5,
  quantityUnit: 'kg',
  unit: 'kg',
  billingType: 'PER_KG',
  totalPrice: 100,
  notes: 'Handle gently',
  createdAt: '2026-11-01T08:00:00Z',
};

const AUDIT = [{
  id: 'audit-1',
  action: 'EDIT',
  changedByName: 'Staff Ana',
  changedAt: '2026-11-02T08:00:00Z',
  reason: '',
  changes: [{ field: 'totalPrice', previousValue: '90.00', newValue: '100.00' }],
}];

const INVOICE = {
  orderCode: 'O-000123',
  createdAt: '2026-11-01T08:00:00Z',
  customerName: 'Sample Customer',
  service: { name: 'Wash and fold', billingType: 'PER_KG', unitPrice: 40 },
  quantity: 2.5,
  quantityUnit: 'kg',
  addOns: [],
  serviceSubtotal: 100,
  addOnsSubtotal: 0,
  total: 100,
  paymentStatus: 'UNPAID',
};

function renderCard(props = {}) {
  return renderToStaticMarkup(React.createElement(OrderDetailCard, { order: ORDER, ...props }));
}

test('staff sees edit and delete controls only on an editable order', () => {
  const editable = renderCard({ role: 'staff' });
  assert.match(editable, /Edit order/);
  assert.match(editable, /aria-label="More order actions"/);
  assert.match(editable, /aria-haspopup="menu"/);
  assert.doesNotMatch(editable, /Paid orders cannot be edited or deleted\./);

  const paid = renderCard({ role: 'staff', order: { ...ORDER, paymentStatus: 'PAID' } });
  assert.doesNotMatch(paid, /Edit order/);
  assert.doesNotMatch(paid, /More order actions/);
  assert.match(paid, /Paid orders cannot be edited or deleted\./);
});

test('staff controls stay hidden for claimed, pending-payment, owner, and customer orders', () => {
  assert.equal(staffOrderControls('staff', ORDER).visible, true);
  assert.equal(staffOrderControls('staff', { ...ORDER, paymentStatus: 'PAID' }).visible, false);
  assert.equal(staffOrderControls('staff', { ...ORDER, paymentStatus: 'PENDING' }).visible, false);
  assert.equal(staffOrderControls('staff', { ...ORDER, stage: 'CLAIMED' }).visible, false);
  assert.equal(staffOrderControls('owner', ORDER).visible, false);
  assert.equal(staffOrderControls('customer', ORDER).visible, false);

  const owner = renderCard({ role: 'owner' });
  assert.doesNotMatch(owner, /Edit order/);
  assert.doesNotMatch(owner, /More order actions/);

  const customer = renderCard({ role: 'customer', customerName: 'Sample Customer', customerMobile: '09171234567', headerSubtitle: 'Laundry order at Sample Laundry' });
  assert.doesNotMatch(customer, /Edit order/);
  assert.doesNotMatch(customer, /More order actions/);
});

test('edit history renders only for staff and owner and only when audit entries exist', () => {
  assert.equal(canViewEditHistory('staff', AUDIT), true);
  assert.equal(canViewEditHistory('owner', AUDIT), true);
  assert.equal(canViewEditHistory('customer', AUDIT), false);
  assert.equal(canViewEditHistory('staff', []), false);

  const staffHistory = renderCard({ role: 'staff', audit: AUDIT });
  assert.match(staffHistory, /Edit history/);
  assert.match(staffHistory, /Staff Ana/);
  assert.match(staffHistory, /totalPrice/);
  assert.match(staffHistory, /90\.00/);
  assert.match(staffHistory, /100\.00/);

  const ownerHistory = renderCard({ role: 'owner', audit: AUDIT });
  assert.match(ownerHistory, /Edit history/);

  const noHistory = renderCard({ role: 'staff' });
  assert.doesNotMatch(noHistory, /Edit history/);

  const customer = renderCard({ role: 'customer', audit: AUDIT });
  assert.doesNotMatch(customer, /Edit history/);
  assert.doesNotMatch(customer, /Staff Ana/);
  assert.doesNotMatch(customer, /totalPrice/);
});

test('customer card shows the order header, name, and contact without history placeholders', () => {
  const markup = renderCard({
    role: 'customer',
    customerName: 'Sample Customer',
    customerMobile: '09171234567',
    linkedAccount: true,
    headerSubtitle: 'Laundry order at Sample Laundry · Created Nov 1, 2026',
  });
  assert.match(markup, /O-000123/);
  assert.match(markup, /Laundry order at Sample Laundry/);
  assert.match(markup, /Sample Customer/);
  assert.match(markup, /09171234567/);
  assert.match(markup, /Contact number/);
  assert.doesNotMatch(markup, /Edit history/);
});

test('the payment row keeps the amount, status pill, method line, and centered actions together', () => {
  const unpaid = renderCard({
    role: 'customer',
    order: { ...ORDER, paymentTiming: 'PAY_AT_CLAIM' },
    paymentActions: React.createElement('button', { type: 'button', className: 'paypal-primary-button' }, 'Pay with PayPal'),
  });
  assert.match(unpaid, /class="order-payment-panel/);
  assert.match(unpaid, /Amount due/);
  assert.match(unpaid, /order-payment-amount/);
  assert.match(unpaid, /order-payment-pill is-unpaid/);
  assert.match(unpaid, /order-payment-method/);
  assert.match(unpaid, /Online payment \(PayPal\) \u2014 Pay when claiming the laundry/);
  assert.match(unpaid, /order-payment-actions[^"]*justify-center/);
  assert.match(unpaid, /paypal-primary-button/);

  const paid = renderCard({ role: 'customer', order: { ...ORDER, paymentStatus: 'PAID', paymentMethod: 'PAYPAL', paidAt: '2026-11-02T08:00:00Z', paidByName: 'Staff Ana' } });
  assert.match(paid, /Amount paid/);
  assert.match(paid, /order-payment-pill is-paid/);
  assert.match(paid, /Paid via Online payment \(PayPal\)/);
  assert.match(paid, /Recorded by Staff Ana/);
});

test('the invoice keeps its own print-area card wrapper', () => {
  const markup = renderToStaticMarkup(React.createElement(
    MemoryRouter,
    null,
    React.createElement(OrderDetailInvoiceCard, { invoice: INVOICE, order: ORDER }),
  ));
  assert.match(markup, /id="invoice-print-area"/);
  assert.match(markup, /class="invoice-print-area"/);
  assert.ok((markup.match(/invoice-print-keep/g) || []).length >= 3, 'header, totals, and payment details stay together on paper');
  assert.match(markup, /Print \/ Save as PDF/);
  assert.match(markup, /Invoice/);
});
