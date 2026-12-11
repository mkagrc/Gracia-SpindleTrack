import assert from 'node:assert/strict';
import test from 'node:test';
import { buildDirectionsUrl, directionsAreApproximate, hasExactLocation } from './maps.js';

const shop = {
  name: 'Bright Laundry',
  address: 'Poblacion',
  municipality: 'Consolacion',
  province: 'Cebu',
  latitude: 10.3772,
  longitude: 123.9578,
};

test('directions use the shop pin without an origin when none is saved', () => {
  assert.equal(
    buildDirectionsUrl(shop),
    'https://www.google.com/maps/dir/?api=1&destination=10.3772,123.9578&travelmode=driving',
  );
});

test('directions start from the customer saved pin', () => {
  assert.equal(
    buildDirectionsUrl(shop, { latitude: 10.3157, longitude: 123.8854 }),
    'https://www.google.com/maps/dir/?api=1&destination=10.3772,123.9578&origin=10.3157,123.8854&travelmode=driving',
  );
  assert.equal(
    buildDirectionsUrl(shop, { lat: 10.3157, lng: 123.8854 }),
    'https://www.google.com/maps/dir/?api=1&destination=10.3772,123.9578&origin=10.3157,123.8854&travelmode=driving',
  );
});

test('ignores origins outside the Philippines and falls back to the address', () => {
  const addressOnly = { name: 'No Pin', address: 'Poblacion', municipality: 'Consolacion', province: 'Cebu' };
  assert.equal(hasExactLocation(addressOnly), false);
  assert.equal(
    buildDirectionsUrl(addressOnly, { latitude: 51.5, longitude: -0.12 }),
    'https://www.google.com/maps/dir/?api=1&destination=Poblacion%2C%20Consolacion%2C%20Cebu&travelmode=driving',
  );
  assert.equal(directionsAreApproximate(addressOnly), true);
});

test('malformed shops produce no directions link', () => {
  assert.equal(buildDirectionsUrl(null), '');
  assert.equal(buildDirectionsUrl({ name: 'Blank' }), '');
});
