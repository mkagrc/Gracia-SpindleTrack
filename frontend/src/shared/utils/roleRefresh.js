/**
 * Helpers that decide when the existing account feeds hint that the signed-in
 * user's role changed, so the shell can re-sync the session without logging out.
 */

/** Shop approval notifications link to /owner; seeing one as a customer means the role changed. */
export function roleRefreshNotificationIds(items, role) {
  if (role !== 'CUSTOMER' || !Array.isArray(items)) return [];
  return items
    .filter((item) => item && item.id && !item.read && item.link === '/owner')
    .map((item) => item.id);
}

/** A pending invitation that disappeared was accepted (or declined) elsewhere. */
export function invitationIdsRemoved(previous, next) {
  if (!Array.isArray(previous) || previous.length === 0) return false;
  const current = new Set(Array.isArray(next) ? next : []);
  return previous.some((id) => !current.has(id));
}
