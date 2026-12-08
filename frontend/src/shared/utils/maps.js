/**
 * Google Maps link builders shared by every Directions / View-on-map action.
 * Shop coordinates are the source of truth; the formatted address is only a
 * fallback when the shop has no exact pin yet.
 */
import { fullShopAddress, isValidPhCoordinate } from '@shared/utils/philippines.js';

export const DIRECTIONS_APPROXIMATE_HINT =
  'Exact map location not set by the shop; directions may be approximate.';

export function formatShopAddress(shop) {
  return fullShopAddress(shop);
}

/** True only when the shop has a usable Philippines pin (never derived from the name). */
export function hasExactLocation(shop) {
  return Boolean(shop) && isValidPhCoordinate(shop.latitude, shop.longitude);
}

export function buildDirectionsUrl(shop) {
  if (!shop) return '';
  if (hasExactLocation(shop)) {
    return `https://www.google.com/maps/dir/?api=1&destination=${shop.latitude},${shop.longitude}&travelmode=driving`;
  }
  const address = formatShopAddress(shop);
  return address
    ? `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(address)}&travelmode=driving`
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
