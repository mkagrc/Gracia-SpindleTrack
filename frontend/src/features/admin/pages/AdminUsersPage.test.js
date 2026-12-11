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
const { AdminUsersPage } = await vite.ssrLoadModule('/src/features/admin/pages/AdminManagementPages.jsx');
const { default: api } = await vite.ssrLoadModule('/src/shared/services/api.js');
after(async () => {
  await vite.close();
  dom.window.close();
});

const ROWS = [
  { id: 'user-1', name: 'Ana Cruz', email: 'ana@example.com', role: 'OWNER', online: true, lastSeen: 1700000000000 },
  { id: 'user-2', name: 'Ben Santos', email: null, role: 'CUSTOMER', online: false, lastSeen: null },
];

const DETAIL = {
  id: 'user-1',
  fullName: 'Ana Cruz',
  email: 'ana@example.com',
  mobileNumber: null,
  address: null,
  hasMapPin: false,
  role: 'OWNER',
  active: true,
  emailVerified: true,
  createdAt: null,
  lastSignInAt: null,
  shopName: null,
  deletionRequested: true,
};

let root = null;
const container = document.getElementById('root');

function apiRoutes() {
  api.get = async (url) => {
    if (url === '/api/admin/account-requests') return { data: [{ userId: 'user-2', type: 'DELETE', status: 'PENDING' }] };
    if (url === '/api/admin/users/user-1') return { data: DETAIL };
    if (url === '/api/admin/users') return { data: { content: ROWS, page: 0, size: 20, totalElements: ROWS.length } };
    return { data: {} };
  };
}

async function mount(t) {
  if (root) {
    await act(async () => { root.unmount(); });
    root = null;
  }
  apiRoutes();
  root = createRoot(container);
  await act(async () => {
    root.render(React.createElement(
      MemoryRouter,
      { initialEntries: ['/admin/users'] },
      React.createElement(Routes, null,
        React.createElement(Route, { path: '/admin/users', element: React.createElement(AdminUsersPage) }),
        React.createElement(Route, { path: '/admin/account-requests', element: React.createElement('div', null, 'Account requests') })),
    ));
  });
  await act(async () => {});
  t.after(async () => {
    if (!root) return;
    await act(async () => { root.unmount(); });
    root = null;
  });
}

const rows = () => [...container.querySelectorAll('tbody tr[role="link"]')];

async function click(element) {
  await act(async () => { element.dispatchEvent(new window.MouseEvent('click', { bubbles: true })); });
  await act(async () => {});
}

test('opening a user row loads the detail view and Back returns to the list', async (t) => {
  await mount(t);
  assert.equal(rows().length, 2);
  await click(rows()[0]);

  assert.equal(container.querySelector('table'), null, 'list is replaced by the detail view');
  assert.match(container.querySelector('h1').textContent, /Ana Cruz/);
  assert.match(container.textContent, /ana@example\.com/);
  assert.match(container.textContent, /Owner/);

  const back = [...container.querySelectorAll('button')].find((button) => /Back to users/.test(button.textContent));
  assert.ok(back, 'Back to users is available');
  await click(back);
  assert.equal(rows().length, 2, 'list is restored');
});

test('missing detail values render as Not set', async (t) => {
  await mount(t);
  await click(rows()[0]);

  const text = container.textContent;
  assert.match(text, /Phone number\s*Not set/);
  assert.match(text, /Created\s*Not set/);
  assert.match(text, /Last sign-in\s*Not set/);
  assert.match(text, /Address\s*Not set/);
  assert.match(text, /Shop\s*Not set/);
  assert.match(text, /No map pin is saved/);
  assert.doesNotMatch(text, /latitude|longitude/i);
});

test('pending deletion requests show a badge on the row and the detail view', async (t) => {
  await mount(t);

  const badges = rows().map((row) => row.querySelector('a[href="/admin/account-requests"]'));
  assert.equal(badges[0], null);
  assert.ok(badges[1], 'only the requested user carries the row badge');
  assert.match(badges[1].textContent, /Deletion requested/);

  await click(rows()[0]);
  const detailBadge = container.querySelector('a[href="/admin/account-requests"]');
  assert.ok(detailBadge, 'detail view links to account requests');
  assert.match(detailBadge.textContent, /Deletion requested/);
  assert.match(container.textContent, /This account has asked to be deleted/);
});
