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
const { default: OrderDetailCard } = await vite.ssrLoadModule('/src/shared/components/OrderDetailCard.jsx');
const { default: EditOrderDialog } = await vite.ssrLoadModule('/src/features/staff/components/EditOrderDialog.jsx');
const { default: api } = await vite.ssrLoadModule('/src/shared/services/api.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const SERVICE = { id: 'svc-1', name: 'Wash and fold', billingType: 'PER_KG', pricePerUnit: 40, unit: 'kg', active: true };
const ORDER = {
  id: 'order-1',
  orderCode: 'O-000123',
  stage: 'READY',
  paymentStatus: 'UNPAID',
  customerName: 'Sample Customer',
  mobile: '09171234567',
  customerUserId: 'customer-1',
  serviceId: 'svc-1',
  serviceName: 'Wash and fold',
  billingType: 'PER_KG',
  quantity: 2.5,
  quantityUnit: 'kg',
  unit: 'kg',
  totalPrice: 100,
  notes: '',
  createdAt: '2026-11-01T08:00:00Z',
};
const INVOICE = { orderCode: 'O-000123', addOns: [], total: 100 };

let saved = 0;
function Harness() {
  const [open, setOpen] = React.useState(false);
  return React.createElement(React.Fragment, null,
    React.createElement('main', { id: 'page-content' }, 'PAGE-CONTENT-MARKER'),
    React.createElement(OrderDetailCard, {
      role: 'staff',
      order: ORDER,
      onEditStart: () => setOpen(true),
      onDeleteStart: () => {},
    }),
    open ? React.createElement(EditOrderDialog, {
      order: ORDER,
      invoice: INVOICE,
      onSaved: () => { saved += 1; setOpen(false); },
      onClose: () => setOpen(false),
    }) : null,
  );
}

let root = null;
const container = document.getElementById('root');

async function mount(t) {
  saved = 0;
  api.get = async (url) => ({ data: String(url).includes('/add-ons') ? [] : [SERVICE] });
  api.patch = async () => ({ data: { orderCode: ORDER.orderCode } });
  root = createRoot(container);
  await act(async () => { root.render(React.createElement(Harness)); });
  t.after(async () => {
    await act(async () => { root.unmount(); });
    root = null;
    document.body.style.overflow = '';
  });
}

const query = (selector) => document.querySelector(selector);
const buttonByText = (text) => [...document.querySelectorAll('button')].find((button) => button.textContent.trim() === text);

async function click(element) {
  await act(async () => {
    element.dispatchEvent(new window.MouseEvent('click', { bubbles: true, cancelable: true }));
  });
}

async function pressEscape() {
  await act(async () => {
    document.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }));
  });
}

async function openDialog() {
  const edit = buttonByText('Edit order');
  assert.ok(edit, 'Edit order button should be rendered for an editable staff order');
  edit.focus();
  await click(edit);
  await act(async () => {});
  const dialog = query('[role="dialog"]');
  assert.ok(dialog, 'dialog should open');
  return { edit, dialog };
}

async function typeInto(element, value) {
  const setValue = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value').set;
  await act(async () => {
    setValue.call(element, value);
    element.dispatchEvent(new window.Event('input', { bubbles: true }));
  });
}

test('clicking Edit order portals a dialog into document.body while the page stays rendered', async (t) => {
  await mount(t);
  const { dialog } = await openDialog();

  assert.equal(dialog.getAttribute('aria-modal'), 'true');
  assert.ok(document.body.contains(dialog), 'dialog belongs to document.body');
  assert.equal(container.contains(dialog), false, 'dialog is not rendered inside the page content');
  assert.match(dialog.textContent, /Edit order O-000123/);
  assert.match(dialog.textContent, /Save changes/);
  assert.ok(buttonByText('Cancel'));
  assert.match(document.getElementById('page-content').textContent, /PAGE-CONTENT-MARKER/);
  assert.match(container.textContent, /O-000123/);
  assert.equal(document.body.style.overflow, 'hidden');
  assert.ok(document.activeElement === dialog || dialog.contains(document.activeElement), 'focus moves into the dialog');
});

test('Escape closes the dialog without changes and returns focus to the Edit button', async (t) => {
  await mount(t);
  const { edit } = await openDialog();

  await pressEscape();
  assert.equal(query('[role="dialog"]'), null);
  assert.equal(document.body.style.overflow, '');
  assert.equal(document.activeElement, edit);
});

test('Cancel closes the dialog when nothing has changed', async (t) => {
  await mount(t);
  await openDialog();

  await click(buttonByText('Cancel'));
  assert.equal(query('[role="dialog"]'), null);
});

test('closing with unsaved changes asks to discard first', async (t) => {
  await mount(t);
  const { dialog } = await openDialog();

  await typeInto(query('textarea'), 'Handle gently');
  await act(async () => {});

  await click(buttonByText('Cancel'));
  assert.ok(document.body.contains(dialog), 'edit dialog stays open while confirming');
  assert.match(document.body.textContent, /Discard changes\?/);

  await click(buttonByText('Keep editing'));
  assert.doesNotMatch(document.body.textContent, /Discard changes\?/);
  assert.ok(document.body.contains(dialog), 'keep editing returns to the form');

  await pressEscape();
  assert.match(document.body.textContent, /Discard changes\?/, 'Escape also asks before discarding');

  await click(buttonByText('Discard'));
  assert.equal(query('[role="dialog"]'), null);
  assert.equal(document.body.style.overflow, '');
});

test('save errors stay inside the open dialog, and success closes it', async (t) => {
  await mount(t);
  await openDialog();

  api.patch = async () => {
    const error = new Error('Request failed with status code 409');
    error.response = { data: { message: 'Order total cannot be changed after payment.' } };
    throw error;
  };
  const save = buttonByText('Save changes');
  assert.equal(save.disabled, false);
  await click(save);
  await act(async () => {});

  const dialog = query('[role="dialog"]');
  assert.ok(dialog, 'dialog stays open after a save error');
  assert.match(dialog.textContent, /Order total cannot be changed after payment\./);
  assert.equal(saved, 0);

  api.patch = async () => ({ data: { orderCode: ORDER.orderCode } });
  await click(buttonByText('Save changes'));
  await act(async () => {});
  assert.equal(query('[role="dialog"]'), null);
  assert.equal(saved, 1);
  assert.match(document.getElementById('page-content').textContent, /PAGE-CONTENT-MARKER/);
});
