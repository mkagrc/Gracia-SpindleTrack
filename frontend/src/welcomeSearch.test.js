import test from 'node:test';
import assert from 'node:assert/strict';
import { nearMeShopTarget, shopSearchTarget } from './welcomeSearch.js';

test('shopSearchTarget falls back to the directory root without a municipality', () => {
  assert.equal(shopSearchTarget(), '/shops');
  assert.equal(shopSearchTarget(''), '/shops');
  assert.equal(shopSearchTarget('   '), '/shops');
});

test('shopSearchTarget trims and encodes the chosen municipality', () => {
  assert.equal(shopSearchTarget('Cebu City'), '/shops?municipality=Cebu+City');
  assert.equal(shopSearchTarget('  Lapu-Lapu  '), '/shops?municipality=Lapu-Lapu');
});

test('nearMeShopTarget targets the directory near-me flow', () => {
  assert.equal(nearMeShopTarget(), '/shops?near=1');
});
