import assert from 'node:assert/strict';
import test, { after } from 'node:test';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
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
const { default: DeleteOrderDialog } = await vite.ssrLoadModule('/src/features/staff/components/DeleteOrderDialog.jsx');
after(async () => vite.close());

test('delete dialog asks for confirmation with an optional reason and danger styling', () => {
  const markup = renderToStaticMarkup(React.createElement(DeleteOrderDialog, {
    order: { orderCode: 'O-000123' },
    loading: false,
    onConfirm: async () => {},
    onCancel: () => {},
  }));
  assert.match(markup, /role="dialog"/);
  assert.match(markup, /aria-modal="true"/);
  assert.match(markup, /Delete O-000123\?/);
  assert.match(markup, /Reason <span[^>]*>\(optional\)<\/span>/);
  assert.match(markup, /0\/300/);
  assert.match(markup, /payment and history records are kept/);
  assert.match(markup, /bg-rose-600/);
  assert.match(markup, /data-autofocus="cancel"/);
});

test('delete dialog shows the backend error inside the dialog', () => {
  const markup = renderToStaticMarkup(React.createElement(DeleteOrderDialog, {
    order: { orderCode: 'O-000124' },
    loading: false,
    error: 'Order is locked.',
    onConfirm: async () => {},
    onCancel: () => {},
  }));
  assert.match(markup, /Order is locked\./);
});
