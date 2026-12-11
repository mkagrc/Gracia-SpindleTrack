import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DIRECTIONS_MESSAGES,
  DIRECTIONS_PROFILE_PATH,
  afterDirectionsGps,
  createDirectionsProfileCache,
  currentGpsPosition,
  currentLocationStart,
  directionsPlan,
  savedAddressStartPoint,
  savedDirectionsHref,
} from './directionsStartPoint.js';

const GPS = { coords: { latitude: 10.3772, longitude: 123.9578 } };
const SAVED = { latitude: 10.3157, longitude: 123.8854 };
const SHOP = { shopId: 's1', name: 'Wash Hub', latitude: 10.2965, longitude: 123.9012 };

function profileWith(locationPrecision) {
  return { ...SAVED, locationPrecision };
}

test('a saved pin is used first for ADDRESS and BARANGAY precision', () => {
  for (const precision of ['ADDRESS', 'BARANGAY']) {
    const plan = directionsPlan({ signedIn: true, location: profileWith(precision), precision });
    assert.equal(plan.mode, 'saved');
    assert.deepEqual(plan.origin, SAVED);
    assert.equal(plan.message, DIRECTIONS_MESSAGES.SAVED);
  }
});

test('CITY precision labels the saved address as approximate', () => {
  const plan = directionsPlan({ signedIn: true, location: profileWith('CITY'), precision: 'city' });
  assert.equal(plan.mode, 'saved');
  assert.deepEqual(plan.origin, SAVED);
  assert.equal(plan.message, DIRECTIONS_MESSAGES.APPROXIMATE);
});

test('an unknown precision still uses the saved pin with the plain label', () => {
  const plan = directionsPlan({ signedIn: true, location: SAVED, precision: '' });
  assert.equal(plan.mode, 'saved');
  assert.equal(plan.message, DIRECTIONS_MESSAGES.SAVED);
});

test('no saved pin (or NONE) falls back to GPS', () => {
  assert.equal(directionsPlan({ signedIn: true, location: null }).mode, 'gps');
  assert.equal(directionsPlan({ signedIn: true, location: profileWith('NONE'), precision: 'NONE' }).mode, 'gps');
  assert.equal(directionsPlan({ signedIn: true, location: { latitude: null, longitude: null } }).mode, 'gps');
  const current = currentLocationStart(GPS);
  assert.equal(current.mode, 'current');
  assert.equal(current.message, DIRECTIONS_MESSAGES.CURRENT);
});

test('GPS denial without a saved pin prompts for the profile address', () => {
  const denied = afterDirectionsGps(directionsPlan({ signedIn: true, location: null }), null);
  assert.equal(denied.mode, 'none');
  assert.equal(denied.message, DIRECTIONS_MESSAGES.SET_ADDRESS);
  assert.equal(denied.profilePath, DIRECTIONS_PROFILE_PATH);
  assert.equal(DIRECTIONS_PROFILE_PATH, '/profile');
});

test('GPS denial keeps an available saved pin', () => {
  const savedPlan = directionsPlan({ signedIn: true, location: profileWith('ADDRESS'), precision: 'ADDRESS' });
  const denied = afterDirectionsGps(savedPlan, null);
  assert.equal(denied.mode, 'saved');
  assert.equal(denied.message, DIRECTIONS_MESSAGES.GPS_FAILED);
});

test('the saved-pin anchor href is ready synchronously before any click', () => {
  const plan = directionsPlan({ signedIn: true, location: profileWith('ADDRESS'), precision: 'ADDRESS' });
  const href = savedDirectionsHref(SHOP, plan);
  assert.match(href, /^https:\/\/www\.google\.com\/maps\/dir\/\?api=1/);
  assert.ok(href.includes(`destination=${SHOP.latitude},${SHOP.longitude}`));
  assert.ok(href.includes(`origin=${SAVED.latitude},${SAVED.longitude}`));
});

test('signed-out visitors get a destination-only href', () => {
  const href = savedDirectionsHref(SHOP, directionsPlan({ signedIn: false }));
  assert.ok(href.includes(`destination=${SHOP.latitude},${SHOP.longitude}`));
  assert.equal(href.includes('origin='), false);
});

test('the profile cache performs at most one read per signed-in session', async () => {
  let calls = 0;
  const cache = createDirectionsProfileCache(async () => {
    calls += 1;
    return profileWith('CITY');
  });
  const session = { userId: 'u1', role: 'CUSTOMER' };
  const [first, second] = await Promise.all([cache.load(session), cache.load(session)]);
  await cache.load(session);
  assert.equal(calls, 1);
  assert.equal(first.locationPrecision, 'CITY');
  assert.equal(second.locationPrecision, 'CITY');
  assert.equal(cache.get(session).locationPrecision, 'CITY');
});

test('a failed profile read is cached and still resolves once', async () => {
  let calls = 0;
  const cache = createDirectionsProfileCache(async () => { calls += 1; throw new Error('offline'); });
  const session = { userId: 'u2' };
  assert.equal(await cache.load(session), null);
  assert.equal(await cache.load(session), null);
  assert.equal(calls, 1);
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
