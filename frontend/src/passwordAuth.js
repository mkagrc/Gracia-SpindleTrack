export const PASSWORD_RESET_MESSAGE =
  'If an account is registered with this email address, a password reset link has been sent. Please check your inbox and your spam folder.';
export const PASSWORD_RESET_COOLDOWN_SECONDS = 60;
export const GOOGLE_ONLY_PASSWORD_MESSAGE =
  'Your account uses Google sign-in, so there is no password to change here.';

export function isEmailPasswordUser(user) {
  return Array.isArray(user?.providerData)
    && user.providerData.some((entry) => entry?.providerId === 'password');
}

export function validatePasswordResetEmail(email) {
  const value = String(email || '').trim();
  if (!value) return 'Enter your email address.';
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) return 'Enter a valid email address.';
  return '';
}

export function validateNewPassword(currentPassword, newPassword, confirmPassword) {
  if (!newPassword) return 'Enter a new password.';
  if (newPassword.length < 8 || !/[A-Za-z]/.test(newPassword) || !/[0-9]/.test(newPassword)) {
    return 'Use at least 8 characters with one letter and one number.';
  }
  if (newPassword === currentPassword) return 'Your new password must differ from your current password.';
  if (newPassword !== confirmPassword) return 'New passwords do not match.';
  return '';
}

export function cooldownRemainingSeconds(cooldownUntilMs, nowMs = Date.now()) {
  if (!Number.isFinite(cooldownUntilMs) || cooldownUntilMs <= nowMs) return 0;
  return Math.ceil((cooldownUntilMs - nowMs) / 1000);
}

export function friendlyPasswordError(error, fallback = 'The password action could not be completed. Please try again.') {
  const code = String(error?.code || '');
  if (code.includes('wrong-password') || code.includes('invalid-credential')) return 'Current password is incorrect.';
  if (code.includes('requires-recent-login')) return 'Please sign in again, then retry.';
  if (code.includes('too-many-requests')) return 'Too many attempts. Try again later.';
  if (code.includes('network-request-failed')) return 'A network error occurred. Check your connection and try again.';
  return fallback;
}

export async function sendPasswordReset({ email, sendReset }) {
  try {
    await sendReset(email);
  } catch (error) {
    if (!String(error?.code || '').includes('user-not-found')) throw error;
  }
  return PASSWORD_RESET_MESSAGE;
}

export async function changePassword({ user, currentPassword, newPassword, reauthenticate, update }) {
  await reauthenticate(user, currentPassword);
  await update(user, newPassword);
  return true;
}
