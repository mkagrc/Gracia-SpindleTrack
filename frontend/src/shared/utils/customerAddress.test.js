import assert from 'node:assert/strict';
import test from 'node:test';
import {
  APPROXIMATE_LOCATION_NOTE,
  GPS_DENIED_MESSAGE,
  GPS_FAILED_MESSAGE,
  composeCustomerAddress,
  geocodeFallbacks,
  gpsAddressFields,
  gpsFailureMessage,
  resolveProfileCoordinates,
  splitCustomerAddress,
} from './customerAddress.js';

test('composes and splits the three customer address fields', () => {
  const fields = { street: ' 12 Mabini St, Barangay Poblacion ', municipality: 'Consolacion', province: ' Cebu ' };
  const address = composeCustomerAddress(fields);
  assert.equal(address, '12 Mabini St, Barangay Poblacion, Consolacion, Cebu');
  assert.deepEqual(splitCustomerAddress(address), {
    street: '12 Mabini St, Barangay Poblacion',
    municipality: 'Consolacion',
    province: 'Cebu',
  });
  assert.deepEqual(splitCustomerAddress(''), { street: '', municipality: '', province: '' });
});

test('a GPS fix fills the municipality and province fields', () => {
  const filled = gpsAddressFields({ municipality: ' Consolacion ', province: ' Cebu' });
  assert.deepEqual(filled, { municipality: 'Consolacion', province: 'Cebu' });
  assert.equal(composeCustomerAddress(filled), 'Consolacion, Cebu');
  assert.equal(gpsAddressFields(null).municipality, '');
});

test('a denied or failed GPS request falls back to the manual fields', () => {
  assert.equal(gpsFailureMessage(1), GPS_DENIED_MESSAGE);
  assert.match(gpsFailureMessage(1), /permission was denied/);
  assert.equal(gpsFailureMessage(2), GPS_FAILED_MESSAGE);
  assert.match(gpsFailureMessage(3), /could not be determined/);
  assert.deepEqual(gpsAddressFields(undefined), { municipality: '', province: '' });
});

const FIELDS = { street: '12 Mabini St, Barangay Poblacion', municipality: 'Consolacion', province: 'Cebu' };
const MISS = { latitude: null, longitude: null, displayName: null };
const HIT = { latitude: 10.3, longitude: 123.9, displayName: 'Cebu' };

function stubGeocode(results) {
  const calls = [];
  const geocode = async (query) => {
    calls.push(query);
    const next = results[calls.length - 1];
    if (next instanceof Error) throw next;
    return next ?? MISS;
  };
  return { geocode, calls };
}

test('fallback queries run from the full address down to the city', () => {
  assert.deepEqual(geocodeFallbacks(FIELDS), [
    { query: '12 Mabini St, Barangay Poblacion, Consolacion, Cebu', locationPrecision: 'ADDRESS' },
    { query: 'Barangay Poblacion, Consolacion, Cebu', locationPrecision: 'BARANGAY' },
    { query: 'Consolacion, Cebu', locationPrecision: 'CITY' },
  ]);
  assert.deepEqual(geocodeFallbacks({ street: '12 Mabini St', municipality: 'Consolacion', province: 'Cebu' }), [
    { query: '12 Mabini St, Consolacion, Cebu', locationPrecision: 'ADDRESS' },
    { query: 'Consolacion, Cebu', locationPrecision: 'CITY' },
  ]);
});

test('an untouched GPS fix wins without any geocode call', async () => {
  const { geocode, calls } = stubGeocode([HIT]);
  const coordinates = await resolveProfileCoordinates({
    address: composeCustomerAddress(FIELDS),
    ...FIELDS,
    gps: { latitude: 10.3772, longitude: 123.9578 },
    addressAtGps: composeCustomerAddress(FIELDS),
    geocode,
  });
  assert.deepEqual(coordinates, { latitude: 10.3772, longitude: 123.9578, locationPrecision: 'GPS' });
  assert.equal(calls.length, 0);
});

test('an edited address is geocoded at ADDRESS level', async () => {
  const { geocode, calls } = stubGeocode([HIT]);
  const coordinates = await resolveProfileCoordinates({
    address: composeCustomerAddress(FIELDS),
    ...FIELDS,
    gps: { latitude: 10.3772, longitude: 123.9578 },
    addressAtGps: 'Old address, Cebu',
    geocode,
  });
  assert.deepEqual(coordinates, { latitude: 10.3, longitude: 123.9, locationPrecision: 'ADDRESS' });
  assert.deepEqual(calls, ['12 Mabini St, Barangay Poblacion, Consolacion, Cebu']);
});

test('a full-address miss falls back to BARANGAY', async () => {
  const { geocode, calls } = stubGeocode([MISS, HIT]);
  const coordinates = await resolveProfileCoordinates({ ...FIELDS, geocode });
  assert.deepEqual(coordinates, { latitude: 10.3, longitude: 123.9, locationPrecision: 'BARANGAY' });
  assert.deepEqual(calls, ['12 Mabini St, Barangay Poblacion, Consolacion, Cebu', 'Barangay Poblacion, Consolacion, Cebu']);
});

test('a barangay miss falls back to CITY', async () => {
  const { geocode, calls } = stubGeocode([MISS, MISS, HIT]);
  const coordinates = await resolveProfileCoordinates({ ...FIELDS, geocode });
  assert.deepEqual(coordinates, { latitude: 10.3, longitude: 123.9, locationPrecision: 'CITY' });
  assert.equal(calls.length, 3);
  assert.equal(calls[2], 'Consolacion, Cebu');
});

test('misses and lookup errors save the address with NONE instead of blocking', async () => {
  const { geocode, calls } = stubGeocode([MISS, MISS, MISS]);
  assert.deepEqual(await resolveProfileCoordinates({ ...FIELDS, geocode }), {
    latitude: null, longitude: null, locationPrecision: 'NONE',
  });
  assert.equal(calls.length, 3);

  const failing = stubGeocode([new Error('lookup unavailable'), MISS, MISS]);
  assert.deepEqual(await resolveProfileCoordinates({ ...FIELDS, geocode: failing.geocode }), {
    latitude: null, longitude: null, locationPrecision: 'NONE',
  });
  assert.equal(APPROXIMATE_LOCATION_NOTE,
    "We couldn't pin your exact street. Use your current location for better directions.");
});

test('an empty address saves no coordinates and makes no geocode call', async () => {
  const { geocode, calls } = stubGeocode([HIT]);
  assert.deepEqual(await resolveProfileCoordinates({ address: '', geocode }), {
    latitude: null, longitude: null, locationPrecision: 'NONE',
  });
  assert.equal(calls.length, 0);
});
