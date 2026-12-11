/**
 * Holds the sign-up profile locally between account creation and the first
 * verified sign-in. It is flushed to /api/me/profile once the backend user
 * document exists, then removed.
 */
const KEY_PREFIX = 'spindletrack.pendingProfile.';

function browserStorage() {
  try {
    return globalThis.localStorage || null;
  } catch {
    return null;
  }
}

export function savePendingProfile(uid, profile, storage = browserStorage()) {
  if (!uid || !profile || !storage) return;
  try {
    storage.setItem(`${KEY_PREFIX}${uid}`, JSON.stringify(profile));
  } catch {
    // A full or disabled storage must never block account creation.
  }
}

export function readPendingProfile(uid, storage = browserStorage()) {
  if (!uid || !storage) return null;
  try {
    const raw = storage.getItem(`${KEY_PREFIX}${uid}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch {
    return null;
  }
}

export function clearPendingProfile(uid, storage = browserStorage()) {
  if (!uid || !storage) return;
  try {
    storage.removeItem(`${KEY_PREFIX}${uid}`);
  } catch {
    // Ignore: a stale entry is retried on the next sign-in.
  }
}
