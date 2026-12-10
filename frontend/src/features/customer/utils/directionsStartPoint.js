/**
 * Chooses the start point for "Get directions" when the customer clicks.
 * GPS is requested only by currentGpsPosition(); the saved profile location
 * is read through fetchProfile only after GPS fails while signed in.
 */
export const DIRECTIONS_MESSAGES = Object.freeze({
  CURRENT: 'Using your current location',
  SAVED: 'Using your saved address',
  APPROXIMATE: 'Using your saved address (approximate)',
  SET_ADDRESS: 'Set your address in your profile',
});

export const DIRECTIONS_PROFILE_PATH = '/profile';

function pinFrom(latitude, longitude) {
  if (latitude === null || latitude === undefined || latitude === '') return null;
  if (longitude === null || longitude === undefined || longitude === '') return null;
  const lat = Number(latitude);
  const lng = Number(longitude);
  return Number.isFinite(lat) && Number.isFinite(lng) ? { latitude: lat, longitude: lng } : null;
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
  const precision = String(profile?.locationPrecision ?? '').trim().toUpperCase();
  if (!origin || precision === 'NONE') return null;
  return {
    origin,
    message: precision === 'CITY' ? DIRECTIONS_MESSAGES.APPROXIMATE : DIRECTIONS_MESSAGES.SAVED,
  };
}

/**
 * GPS first, then the profile location for signed-in customers. Visitors keep
 * the existing behavior: no saved location, so directions open without one.
 */
export async function chooseDirectionsStartPoint({ position, signedIn = false, fetchProfile } = {}) {
  const current = pinFrom(position?.coords?.latitude, position?.coords?.longitude);
  if (current) return { origin: current, message: DIRECTIONS_MESSAGES.CURRENT };
  if (!signedIn || typeof fetchProfile !== 'function') return { origin: null, message: '' };
  let profile = null;
  try {
    profile = await fetchProfile();
  } catch {
    profile = null;
  }
  const saved = savedAddressStartPoint(profile);
  if (saved) return saved;
  return { origin: null, message: DIRECTIONS_MESSAGES.SET_ADDRESS, profilePath: DIRECTIONS_PROFILE_PATH };
}

/** Opens a tab during the click gesture so the later Maps navigation is not blocked. */
export function reserveDirectionsTab(open = globalThis.open) {
  if (typeof open !== 'function') return null;
  const tab = open('about:blank', '_blank');
  if (tab) tab.opener = null;
  return tab;
}

/** Navigates the reserved tab, or closes it when no directions should open. */
export function finishDirectionsTab(tab, url, open = globalThis.open) {
  if (!url) {
    if (tab && !tab.closed) tab.close();
    return;
  }
  if (tab && !tab.closed) {
    tab.location.replace(url);
    return;
  }
  if (typeof open === 'function') open(url, '_blank', 'noopener,noreferrer');
}