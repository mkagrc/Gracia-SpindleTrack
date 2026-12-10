import { CEBU_MUNICIPALITIES } from './cebuMunicipalities.js';

export const ADDRESS_NOT_FOUND_MESSAGE = 'Address not found. Check the barangay and city.';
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
 * Coordinates to save with a customer address.
 * Keeps the GPS fix when the address was not edited after using the button,
 * otherwise uses the forward-geocode result. Returns null when the address
 * could not be geocoded.
 */
export function resolveProfileCoordinates({ address, gps, addressAtGps, geocoded } = {}) {
  const composed = String(address ?? '').trim();
  if (!composed) return { latitude: null, longitude: null };
  if (gps && addressAtGps != null && composed === String(addressAtGps).trim()) {
    return { latitude: Number(gps.latitude), longitude: Number(gps.longitude) };
  }
  if (geocoded && geocoded.latitude != null && geocoded.longitude != null) {
    return { latitude: Number(geocoded.latitude), longitude: Number(geocoded.longitude) };
  }
  return null;
}
