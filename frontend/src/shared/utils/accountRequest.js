export const RECENT_LOGIN_WINDOW_MS = 10 * 60 * 1000;

const TYPE_LABELS = { DEACTIVATE: 'Deactivation', DELETE: 'Account deletion' };
const STATUS_LABELS = { PENDING: 'Awaiting review', APPROVED: 'Approved', REJECTED: 'Rejected' };

export function requestTypeLabel(type) {
  return TYPE_LABELS[type] || 'Account request';
}

export function requestStatusLabel(status) {
  return STATUS_LABELS[status] || status || 'Unknown';
}

export function isRecentLogin(lastSignInTime, nowMs = Date.now()) {
  const signedInAt = Date.parse(lastSignInTime || '');
  if (!Number.isFinite(signedInAt)) return false;
  const age = nowMs - signedInAt;
  return age >= 0 && age <= RECENT_LOGIN_WINDOW_MS;
}

export function accountRequestMessage(type) {
  return type === 'DELETE'
    ? 'Your account will be permanently deleted. Orders, payments and history are kept but no longer linked to you. This cannot be undone.'
    : 'Your account will be disabled and you will be signed out. A platform administrator must reactivate it before you can sign in again.';
}
