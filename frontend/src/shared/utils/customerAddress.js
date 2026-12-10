import { CEBU_MUNICIPALITIES } from './cebuMunicipalities.js';

export const APPROXIMATE_LOCATION_NOTE = "We couldn't pin your exact street. Use your current location for better directions.";
export const GPS_DENIED_MESSAGE = 'Location permission was denied. Type your address instead.';
export const GPS_FAILED_MESSAGE = 'Your location could not be determined. Type your address instead.';

/** Joins the three customer address fields into the single stored address value. */
export function composeCustomerAddress({ street = '', municipality = '', province = '' } = {}) {
  return [street, municipality, province]
    .map((value) => String(value ?? '').trim())
    .filter(Boolean)
    .join(', ');
}

/** Splits a stored address back into Street/Barangay, Municipality/City, and Province. */
export function splitCustomerAddress(address) {
  const parts = String(address ?? '').split(',').map((part) => part.trim()).filter(Boolean);
  if (!parts.length) return { street: '', municipality: '', province: '' };
  const province = parts.length > 1 ? parts[parts.length - 1] : '';
  const candidate = parts.length > 2 ? parts[parts.length - 2] : '';
  const municipality = CEBU_MUNICIPALITIES.includes(candidate) ? candidate : '';
  const streetParts = parts.slice(0, parts.length - (municipality ? 2 : province ? 1 : 0));
  return { street: streetParts.join(', '), municipality, province };
}

/** Maps a reverse-geocode result onto the editable customer address fields. */
export function gpsAddressFields(result) {
  return {
    municipality: String(result?.municipality ?? '').trim(),
    province: String(result?.province ?? '').trim(),
  };
}

/** Short message for a failed browser geolocation request (code 1 = permission denied). */
export function gpsFailureMessage(code) {
  return code === 1 ? GPS_DENIED_MESSAGE : GPS_FAILED_MESSAGE;
}

/**
 * Successive forward-geocode attempts for a customer address, most precise
 * first. Duplicate queries are dropped so each level costs at most one call.
 */
export function geocodeFallbacks({ street = '', municipality = '', province = '' } = {}) {
  const full = composeCustomerAddress({ street, municipality, province });
  const parts = String(street ?? '').split(',').map((part) => part.trim()).filter(Boolean);
  const barangay = parts.length > 1 ? parts[parts.length - 1] : '';
  const attempts = [{ query: full, locationPrecision: 'ADDRESS' }];
  if (barangay) {
    attempts.push({ query: composeCustomerAddress({ street: barangay, municipality, province }), locationPrecision: 'BARANGAY' });
  }
  attempts.push({ query: composeCustomerAddress({ municipality, province }), locationPrecision: 'CITY' });
  const seen = new Set();
  return attempts.filter(({ query }) => {
    const key = query.toLowerCase();
    if (!query || seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

/**
 * Coordinates to save with a customer address, in fallback order:
 * an unchanged GPS fix, the full address, barangay + city + province, then
 * city + province. Never blocks a save: a geocode that finds nothing (or
 * fails) falls through to the next level and finally to NONE.
 */
export async function resolveProfileCoordinates({
  address, street, municipality, province, gps, addressAtGps, geocode,
} = {}) {
  const composed = String(address ?? '').trim()
    || composeCustomerAddress({ street, municipality, province });
  if (composed && gps && gps.latitude != null && gps.longitude != null
    && addressAtGps != null && composed === String(addressAtGps).trim()) {
    return { latitude: Number(gps.latitude), longitude: Number(gps.longitude), locationPrecision: 'GPS' };
  }
  if (composed && typeof geocode === 'function') {
    for (const attempt of geocodeFallbacks({ street, municipality, province })) {
      try {
        const result = await geocode(attempt.query);
        if (result?.latitude != null && result?.longitude != null) {
          return {
            latitude: Number(result.latitude),
            longitude: Number(result.longitude),
            locationPrecision: attempt.locationPrecision,
          };
        }
      } catch {
        // Try the next, broader level instead of blocking the save.
      }
    }
  }
  return { latitude: null, longitude: null, locationPrecision: 'NONE' };
}
