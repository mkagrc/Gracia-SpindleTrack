/**
 * Chooses the start point for "Get directions": the saved profile location is
 * used first and browser GPS is only the fallback. Maps URLs are built
 * synchronously so anchors are ready before any click, and no blank tab is
 * ever reserved.
 */
import { isValidPhCoordinate } from '../../../shared/utils/philippines.js';
import { buildDirectionsUrl } from '../../../shared/utils/maps.js';

export const DIRECTIONS_MESSAGES = Object.freeze({
  CURRENT: 'Using your current location',
  SAVED: 'Using your saved address',
  APPROXIMATE: 'Using your saved address (approximate)',
  SET_ADDRESS: 'Set your address in your profile',
  USE_CURRENT: 'Use my current location instead',
  GPS_FAILED: "We couldn't get your current location.",
  OPEN: 'Open directions',
  BUSY: 'Getting your location…',
});

export const DIRECTIONS_PROFILE_PATH = '/profile';

const PRECISIONS = new Set(['GPS', 'ADDRESS', 'BARANGAY', 'CITY', 'NONE']);

function pinFrom(latitude, longitude) {
  if (latitude === null || latitude === undefined || latitude === '') return null;
  if (longitude === null || longitude === undefined || longitude === '') return null;
  const lat = Number(latitude);
  const lng = Number(longitude);
  return isValidPhCoordinate(lat, lng) ? { latitude: lat, longitude: lng } : null;
}

export function normalizePrecision(value) {
  const text = String(value ?? '').trim().toUpperCase();
  return PRECISIONS.has(text) ? text : '';
}

/** Resolves the browser geolocation once; denial or failure resolves to null. */
export function currentGpsPosition({
  geolocation = globalThis.navigator?.geolocation,
  timeout = 10000,
} = {}) {
  return new Promise((resolve) => {
    if (!geolocation?.getCurrentPosition) { resolve(null); return; }
    try {
      geolocation.getCurrentPosition(
        (position) => resolve(position ?? null),
        () => resolve(null),
        { enableHighAccuracy: true, timeout },
      );
    } catch {
      resolve(null);
    }
  });
}

/** Saved profile pin and label, or null when the profile must not be used. */
export function savedAddressStartPoint(profile) {
  const origin = pinFrom(profile?.latitude, profile?.longitude);
  const precision = normalizePrecision(profile?.locationPrecision);
  if (!origin || precision === 'NONE') return null;
  return {
    origin,
    message: precision === 'CITY' ? DIRECTIONS_MESSAGES.APPROXIMATE : DIRECTIONS_MESSAGES.SAVED,
  };
}

/**
 * Saved pin first for signed-in users. NONE (or a missing pin) means there is
 * no saved location, so the caller falls back to GPS. An unknown precision
 * still uses the saved pin with the plain "Using your saved address" label.
 */
export function directionsPlan({ signedIn = false, location = null, precision = '' } = {}) {
  if (!signedIn) return { mode: 'guest', origin: null, message: '' };
  const saved = savedAddressStartPoint({ ...(location || {}), locationPrecision: precision });
  if (saved) return { mode: 'saved', ...saved };
  return { mode: 'gps', origin: null, message: '' };
}

/** Href for the saved-pin anchor; ready during render, before any click. */
export function savedDirectionsHref(shop, plan) {
  return buildDirectionsUrl(shop, plan?.mode === 'saved' ? plan.origin : null) || '';
}

export function currentLocationStart(position) {
  const origin = pinFrom(position?.coords?.latitude, position?.coords?.longitude);
  return origin ? { mode: 'current', origin, message: DIRECTIONS_MESSAGES.CURRENT } : null;
}

/** GPS outcome: current location, the saved pin again, or the profile prompt. */
export function afterDirectionsGps(plan, position) {
  const current = currentLocationStart(position);
  if (current) return current;
  if (plan?.mode === 'saved') return { ...plan, message: DIRECTIONS_MESSAGES.GPS_FAILED };
  return {
    mode: 'none',
    origin: null,
    message: DIRECTIONS_MESSAGES.SET_ADDRESS,
    profilePath: DIRECTIONS_PROFILE_PATH,
  };
}

/** Opens the URL in a new tab; a blocked popup returns false so the UI can link. */
export function openDirectionsTab(url, open = globalThis.open) {
  if (!url || typeof open !== 'function') return false;
  const tab = open(url, '_blank');
  if (!tab) return false;
  try { tab.opener = null; } catch { /* cross-origin windows cannot be touched */ }
  return true;
}

/**
 * At most one profile read per signed-in session. The result (including a
 * failure) is cached in memory so precision is never polled.
 */
export function createDirectionsProfileCache(fetchProfile) {
  let key = '';
  let settled = false;
  let value = null;
  let pending = null;

  const sessionKey = (session) => String(session?.userId || session?.email || '');
  const clear = () => { key = ''; settled = false; value = null; pending = null; };

  return {
    load(session) {
      const nextKey = sessionKey(session);
      if (!nextKey || typeof fetchProfile !== 'function') return Promise.resolve(null);
      if (key !== nextKey) { key = nextKey; settled = false; value = null; pending = null; }
      if (settled) return Promise.resolve(value);
      if (!pending) {
        pending = Promise.resolve()
          .then(() => fetchProfile())
          .then((profile) => { value = profile || null; return value; })
          .catch(() => null)
          .finally(() => { settled = true; pending = null; });
      }
      return pending;
    },
    get(session) {
      return sessionKey(session) && sessionKey(session) === key && settled ? value : null;
    },
    reset: clear,
  };
}
