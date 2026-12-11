import assert from 'node:assert/strict';
import test from 'node:test';
import { readFileSync } from 'node:fs';

const css = readFileSync(new URL('./index.css', import.meta.url), 'utf8');

test('the printable page is US Letter with half-inch margins', () => {
  assert.match(css, /@page\s*\{\s*size:\s*letter;\s*margin:\s*0\.5in;\s*\}/);
  assert.doesNotMatch(css, /@page\s*\{[^}]*size:\s*auto/);
});

test('print media rules exist and only the invoice print area stays visible', () => {
  const printMedia = css.indexOf('@media print');
  const pageRule = css.indexOf('@page');
  assert.ok(printMedia >= 0, 'index.css includes a @media print block');
  assert.ok(printMedia < pageRule, 'the letter @page rule lives inside @media print');

  assert.match(css, /body:has\(#invoice-print-area\)\s*\*\s*\{\s*visibility:\s*hidden !important;\s*\}/);
  // The visible rule needs a specificity above the hidden `body:has(...) *` rule.
  assert.match(css, /body:has\(#invoice-print-area\) #invoice-print-area,\s*body:has\(#invoice-print-area\) #invoice-print-area \*\s*\{\s*visibility:\s*visible !important;\s*\}/);
  assert.match(css, /#invoice-print-area .invoice-print-root \{/);
});

test('print resets entry animations so the page renders its content', () => {
  const block = css.slice(css.indexOf('@media print'), css.indexOf('/* Welcome hero motion'));
  assert.match(block, /\*, \*::before, \*::after\s*\{\s*animation:\s*none !important;\s*transition:\s*none !important;\s*\}/);
});

test('print output is black on white without shadows or dark backgrounds', () => {
  const block = css.slice(css.indexOf('@media print'), css.indexOf('/* Welcome hero motion'));
  assert.match(block, /color:\s*#000 !important;/);
  assert.match(block, /background:\s*#fff !important;/);
  assert.match(block, /box-shadow:\s*none !important;/);
  assert.match(block, /background:\s*transparent !important;/);
});

test('controls and print-hidden elements are removed and tables keep rows together', () => {
  assert.match(css, /#invoice-print-area \.invoice-print-hide,\s*#invoice-print-area button\s*\{\s*display:\s*none !important;\s*\}/);
  assert.match(css, /#invoice-print-area thead\s*\{\s*display:\s*table-header-group;\s*\}/);
  assert.match(css, /#invoice-print-area tr,\s*#invoice-print-area td,\s*#invoice-print-area th\s*\{[^}]*break-inside:\s*avoid !important;[^}]*page-break-inside:\s*avoid !important;/);
  assert.match(css, /#invoice-print-area \.invoice-print-keep\s*\{\s*break-inside:\s*avoid !important;\s*page-break-inside:\s*avoid !important;\s*\}/);
  assert.match(css, /#invoice-print-area table\s*\{[^}]*min-width:\s*0 !important;/);
});

test('body chrome before the invoice does not create blank pages', () => {
  assert.match(css, /body:has\(#invoice-print-area\) :is\(nav, aside, header, footer, button, \.no-print\):not\(#invoice-print-area \*\)\s*\{\s*display:\s*none !important;\s*\}/);
  assert.match(css, /body:has\(#invoice-print-area\) :has\(\+ #invoice-print-area\)\s*\{\s*display:\s*none !important;\s*\}/);
});
