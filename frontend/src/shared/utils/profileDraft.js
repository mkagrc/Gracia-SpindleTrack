import { isValidPhCoordinate } from './philippines.js';
import { PHILIPPINE_MOBILE_MESSAGE, normalizePhilippineMobile } from './philippineMobile.js';

const hasCoordinate = (value) => value !== null && value !== undefined && value !== ''
  && Number.isFinite(Number(value));

/**
 * Validates profile fields shared by the sign-up form and the profile editor.
 * Returns an error message, or '' when the draft can be saved.
 */
export function validateProfileDraft({
  fullName,
  mobileNumber,
  address,
  latitude,
  longitude,
  requireMobile = false,
  requireAddress = false,
  requireLocation = false,
}) {
  const name = String(fullName ?? '').trim();
  if (!name) return 'Full name is required.';
  if (name.length > 160) return 'Full name must be 160 characters or fewer.';

  const mobile = String(mobileNumber ?? '').trim();
  if (requireMobile && !mobile) return 'Mobile number is required.';
  if (mobile && !normalizePhilippineMobile(mobile)) return PHILIPPINE_MOBILE_MESSAGE;

  const streetAddress = String(address ?? '').trim();
  if (streetAddress.length > 500) return 'Address must be 500 characters or fewer.';
  if (requireAddress && !streetAddress) return 'Address is required.';

  const hasLat = hasCoordinate(latitude);
  const hasLng = hasCoordinate(longitude);
  if (hasLat !== hasLng) return 'Choose your location on the map.';
  if (hasLat && !isValidPhCoordinate(latitude, longitude)) {
    return 'Choose a pin inside the Philippines.';
  }
  if (requireLocation && !hasLat) return 'Choose your location on the map.';
  return '';
}
