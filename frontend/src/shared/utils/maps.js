/**
 * Google Maps link builders shared by every Directions / View-on-map action.
 * Shop coordinates are the source of truth; the formatted address is only a
 * fallback when the shop has no exact pin yet.
 */
import { fullShopAddress, isValidPhCoordinate } from './philippines.js';

export const DIRECTIONS_APPROXIMATE_HINT =
  'Exact map location not set by the shop; directions may be approximate.';

export function formatShopAddress(shop) {
  return fullShopAddress(shop);
}

/** True only when the shop has a usable Philippines pin (never derived from the name). */
export function hasExactLocation(shop) {
  return Boolean(shop) && isValidPhCoordinate(shop.latitude, shop.longitude);
}

const toNumber = (value) => {
  if (value === null || value === undefined || value === '') return null;
  const parsed = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
};

/** Accepts either { latitude, longitude } (session/profile) or { lat, lng }. */
function originCoordinate(origin) {
  if (!origin) return null;
  const lat = toNumber(origin.latitude ?? origin.lat);
  const lng = toNumber(origin.longitude ?? origin.lng);
  return isValidPhCoordinate(lat, lng) ? `${lat},${lng}` : null;
}

export function buildDirectionsUrl(shop, origin = null) {
  if (!shop) return '';
  const originParam = originCoordinate(origin);
  const suffix = `${originParam ? `&origin=${originParam}` : ''}&travelmode=driving`;
  if (hasExactLocation(shop)) {
    return `https://www.google.com/maps/dir/?api=1&destination=${shop.latitude},${shop.longitude}${suffix}`;
  }
  const address = formatShopAddress(shop);
  return address
    ? `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(address)}${suffix}`
    : '';
}

export function buildViewOnMapUrl(shop) {
  if (!shop) return '';
  if (hasExactLocation(shop)) {
    return `https://www.google.com/maps/search/?api=1&query=${shop.latitude},${shop.longitude}`;
  }
  const address = formatShopAddress(shop);
  return address
    ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(address)}`
    : '';
}

/** Directions URL needs the approximate hint when it falls back to text. */
export function directionsAreApproximate(shop) {
  return Boolean(buildDirectionsUrl(shop)) && !hasExactLocation(shop);
}
