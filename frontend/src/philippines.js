/**
 * Shared Philippines coordinate helpers.
 * Every screen that reads or saves shop coordinates uses these bounds so the
 * public map, "Near me", and the owner profile agree with each other.
 */

export const PH_BOUNDS = Object.freeze({
  minLat: 4.5,
  maxLat: 21.5,
  minLng: 116.0,
  maxLng: 127.0,
});

export const PH_MAX_BOUNDS = Object.freeze([
  [PH_BOUNDS.minLat, PH_BOUNDS.minLng],
  [PH_BOUNDS.maxLat, PH_BOUNDS.maxLng],
]);

export const PH_DEFAULT_CENTER = Object.freeze([10.3157, 123.8854]);

const toNumber = (value) => {
  if (value === null || value === undefined || value === '') return null;
  const parsed = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(parsed) ? parsed : null;
};

export function isValidPhCoordinate(lat, lng) {
  const latitude = toNumber(lat);
  const longitude = toNumber(lng);
  if (latitude === null || longitude === null) return false;
  if (latitude === 0 && longitude === 0) return false;
  return latitude >= PH_BOUNDS.minLat && latitude <= PH_BOUNDS.maxLat
    && longitude >= PH_BOUNDS.minLng && longitude <= PH_BOUNDS.maxLng;
}

/**
 * Classifies a shop's stored coordinates.
 * Returns null for a valid Philippines pin, otherwise:
 *   'missing'      – absent, non-numeric, or exactly 0,0
 *   'swapped'      – latitude/longitude look reversed (e.g. 123.x, 10.x)
 *   'out-of-bounds' – numeric but outside the Philippines
 */
export function phCoordinateIssue(lat, lng) {
  const latitude = toNumber(lat);
  const longitude = toNumber(lng);
  if (latitude === null || longitude === null) return 'missing';
  if (latitude === 0 && longitude === 0) return 'missing';
  if (isValidPhCoordinate(latitude, longitude)) return null;

  const swapped = longitude >= PH_BOUNDS.minLat && longitude <= PH_BOUNDS.maxLat
    && latitude >= PH_BOUNDS.minLng && latitude <= PH_BOUNDS.maxLng;
  return swapped ? 'swapped' : 'out-of-bounds';
}

const warnedShops = new Set();

/** Logs a single warning per shop without ever changing the stored data. */
export function warnInvalidShopCoordinate(shop) {
  if (!shop) return;
  const issue = phCoordinateIssue(shop.latitude, shop.longitude);
  if (!issue) return;
  const key = `${shop.shopId || shop.id || shop.name}:${shop.latitude}:${shop.longitude}`;
  if (warnedShops.has(key)) return;
  warnedShops.add(key);
  const label = shop.name || shop.shopId || 'Shop';
  console.warn(
    `[SpindleTrack] ${label} has ${issue} coordinates (latitude=${shop.latitude ?? 'none'}, longitude=${shop.longitude ?? 'none'}). `
    + 'It is hidden from the Philippines map; fix the pin in Shop Profile.',
  );
}

/** Joins street, barangay, municipality, and province without repeating parts. */
export function fullShopAddress(shop) {
  if (!shop) return '';
  const parts = [shop.address, shop.municipality, shop.province]
    .map((value) => String(value || '').trim())
    .filter(Boolean);
  const unique = [];
  for (const part of parts) {
    const lower = part.toLowerCase();
    if (!unique.some((existing) => {
      const other = existing.toLowerCase();
      return other === lower || lower.includes(other) || other.includes(lower);
    })) {
      unique.push(part);
    }
  }
  return unique.join(', ');
}

/** True when a GPS fix is usable for shop distance sorting in the Philippines. */
export function isPhLocationOutside(lat, lng) {
  const latitude = toNumber(lat);
  const longitude = toNumber(lng);
  if (latitude === null || longitude === null) return false;
  return !isValidPhCoordinate(latitude, longitude);
}
