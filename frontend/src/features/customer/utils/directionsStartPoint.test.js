import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DIRECTIONS_MESSAGES,
  DIRECTIONS_PROFILE_PATH,
  chooseDirectionsStartPoint,
  currentGpsPosition,
  savedAddressStartPoint,
} from './directionsStartPoint.js';

const GPS = { coords: { latitude: 10.3772, longitude: 123.9578 } };
const SAVED = { latitude: 10.3157, longitude: 123.8854 };

function profileWith(locationPrecision) {
  return { ...SAVED, locationPrecision };
}

test('GPS success uses the current location without reading the profile', async () => {
  let profileReads = 0;
  const start = await chooseDirectionsStartPoint({
    position: GPS,
    signedIn: true,
    fetchProfile: async () => { profileReads += 1; return profileWith('ADDRESS'); },
  });
  assert.deepEqual(start, {
    origin: { latitude: 10.3772, longitude: 123.9578 },
    message: DIRECTIONS_MESSAGES.CURRENT,
  });
  assert.equal(profileReads, 0);
});

test('GPS denied falls back to an ADDRESS or BARANGAY profile location', async () => {
  for (const precision of ['ADDRESS', 'BARANGAY']) {
    const start = await chooseDirectionsStartPoint({
      position: null,
      signedIn: true,
      fetchProfile: async () => profileWith(precision),
    });
    assert.deepEqual(start, { origin: SAVED, message: DIRECTIONS_MESSAGES.SAVED });
  }
});

test('GPS denied with CITY precision labels the saved address as approximate', async () => {
  const start = await chooseDirectionsStartPoint({
    position: null,
    signedIn: true,
    fetchProfile: async () => profileWith('CITY'),
  });
  assert.deepEqual(start, { origin: SAVED, message: DIRECTIONS_MESSAGES.APPROXIMATE });
});

test('GPS denied with NONE or no saved pin asks for a profile address', async () => {
  for (const profile of [profileWith('NONE'), { latitude: null, longitude: null, locationPrecision: 'ADDRESS' }, null]) {
    const start = await chooseDirectionsStartPoint({
      position: null,
      signedIn: true,
      fetchProfile: async () => profile,
    });
    assert.deepEqual(start, {
      origin: null,
      message: DIRECTIONS_MESSAGES.SET_ADDRESS,
      profilePath: DIRECTIONS_PROFILE_PATH,
    });
  }
});

test('a failed profile read is treated as no saved location', async () => {
  const start = await chooseDirectionsStartPoint({
    position: null,
    signedIn: true,
    fetchProfile: async () => { throw new Error('offline'); },
  });
  assert.equal(start.origin, null);
  assert.equal(start.message, DIRECTIONS_MESSAGES.SET_ADDRESS);
});

test('visitors keep the no-saved-location behavior without reading a profile', async () => {
  let profileReads = 0;
  const start = await chooseDirectionsStartPoint({
    position: null,
    signedIn: false,
    fetchProfile: async () => { profileReads += 1; return profileWith('ADDRESS'); },
  });
  assert.deepEqual(start, { origin: null, message: '' });
  assert.equal(profileReads, 0);
});

test('savedAddressStartPoint ignores NONE and missing pins', () => {
  assert.equal(savedAddressStartPoint(profileWith('NONE')), null);
  assert.equal(savedAddressStartPoint({ latitude: 10.3, longitude: null }), null);
});

test('currentGpsPosition resolves once and degrades to null', async () => {
  const success = {
    getCurrentPosition: (onSuccess) => onSuccess(GPS),
  };
  assert.deepEqual(await currentGpsPosition({ geolocation: success }), GPS);
  const denied = { getCurrentPosition: (_ok, onError) => onError({ code: 1 }) };
  assert.equal(await currentGpsPosition({ geolocation: denied }), null);
  assert.equal(await currentGpsPosition({ geolocation: {} }), null);
});