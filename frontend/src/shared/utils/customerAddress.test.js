import assert from 'node:assert/strict';
import test from 'node:test';
import {
  ADDRESS_NOT_FOUND_MESSAGE,
  GPS_DENIED_MESSAGE,
  GPS_FAILED_MESSAGE,
  composeCustomerAddress,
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

test('a geocode miss blocks the address and returns no coordinates', () => {
  const coordinates = resolveProfileCoordinates({
    address: 'Poblacion, Consolacion, Cebu',
    gps: null,
    addressAtGps: null,
    geocoded: { latitude: null, longitude: null },
  });
  assert.equal(coordinates, null);
  assert.equal(ADDRESS_NOT_FOUND_MESSAGE, 'Address not found. Check the barangay and city.');
});

test('changed addresses use the geocoder while an untouched GPS address keeps the fix', () => {
  const gps = { latitude: 10.3772, longitude: 123.9578 };
  assert.deepEqual(
    resolveProfileCoordinates({
      address: 'Poblacion, Consolacion, Cebu',
      gps,
      addressAtGps: 'Poblacion, Consolacion, Cebu',
      geocoded: { latitude: 10.1, longitude: 123.1 },
    }),
    { latitude: 10.3772, longitude: 123.9578 },
  );
  assert.deepEqual(
    resolveProfileCoordinates({
      address: 'Basak, Mandaue, Cebu',
      gps,
      addressAtGps: 'Poblacion, Consolacion, Cebu',
      geocoded: { latitude: 10.3, longitude: 123.9 },
    }),
    { latitude: 10.3, longitude: 123.9 },
  );
  assert.deepEqual(
    resolveProfileCoordinates({ address: '', gps, addressAtGps: null, geocoded: null }),
    { latitude: null, longitude: null },
  );
});
