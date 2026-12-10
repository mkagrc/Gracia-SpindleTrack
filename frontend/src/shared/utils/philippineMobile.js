/**
 * Normalizes Philippine mobile numbers to the local 11-digit form (09XXXXXXXXX).
 * Mirrors the backend rule so the form and the API agree on what is valid.
 */
export const PHILIPPINE_MOBILE_MESSAGE =
  'Enter a valid Philippine mobile number (e.g. 09171234567).';

export function normalizePhilippineMobile(value) {
  let digits = String(value ?? '').replace(/\D/g, '');
  if (digits.startsWith('63') && digits.length === 12) digits = digits.slice(2);
  else if (digits.startsWith('63') && digits.length === 11) digits = `0${digits.slice(2)}`;
  if (!digits.startsWith('0') && digits.length === 10) digits = `0${digits}`;
  return /^09\d{9}$/.test(digits) ? digits : null;
}
