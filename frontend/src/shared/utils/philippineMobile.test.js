import assert from 'node:assert/strict';
import test from 'node:test';
import { normalizePhilippineMobile } from './philippineMobile.js';

test('normalizes local, separator, country-code, and bare forms', () => {
  assert.equal(normalizePhilippineMobile('09171234567'), '09171234567');
  assert.equal(normalizePhilippineMobile('0917-123-4567'), '09171234567');
  assert.equal(normalizePhilippineMobile('+63 917 123 4567'), '09171234567');
  assert.equal(normalizePhilippineMobile('639171234567'), '09171234567');
  assert.equal(normalizePhilippineMobile('9171234567'), '09171234567');
});

test('rejects numbers that are not Philippine mobiles', () => {
  assert.equal(normalizePhilippineMobile(''), null);
  assert.equal(normalizePhilippineMobile(null), null);
  assert.equal(normalizePhilippineMobile('12345'), null);
  assert.equal(normalizePhilippineMobile('0212345678'), null);
  assert.equal(normalizePhilippineMobile('0917123456'), null);
  assert.equal(normalizePhilippineMobile('091712345678'), null);
});
