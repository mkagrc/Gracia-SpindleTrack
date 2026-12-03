import assert from 'node:assert/strict';
import test from 'node:test';
import {
  GOOGLE_ONLY_PASSWORD_MESSAGE,
  PASSWORD_RESET_COOLDOWN_SECONDS,
  PASSWORD_RESET_MESSAGE,
  changePassword,
  cooldownRemainingSeconds,
  friendlyPasswordError,
  isEmailPasswordUser,
  sendPasswordReset,
  validateNewPassword,
  validatePasswordResetEmail,
} from './passwordAuth.js';

test('password reset email validation returns clear messages', () => {
  assert.equal(validatePasswordResetEmail(''), 'Enter your email address.');
  assert.equal(validatePasswordResetEmail('not-an-email'), 'Enter a valid email address.');
  assert.equal(validatePasswordResetEmail('person@example.com'), '');
});

test('password reset message is identical for existing and non-existing emails', async () => {
  const existing = await sendPasswordReset({ email: 'exists@example.com', sendReset: async () => {} });
  const missing = await sendPasswordReset({
    email: 'missing@example.com',
    sendReset: async () => { throw Object.assign(new Error('missing'), { code: 'auth/user-not-found' }); },
  });
  assert.equal(
    existing,
    'If an account is registered with this email address, a password reset link has been sent. Please check your inbox and your spam folder.',
  );
  assert.equal(existing, PASSWORD_RESET_MESSAGE);
  assert.equal(missing, PASSWORD_RESET_MESSAGE);
});

test('password reset propagates non-enumeration errors', async () => {
  await assert.rejects(
    () => sendPasswordReset({ email: 'person@example.com', sendReset: async () => {
      throw Object.assign(new Error('busy'), { code: 'auth/too-many-requests' });
    } }),
    (error) => error.code === 'auth/too-many-requests',
  );
});

test('new password validator enforces length, character classes, difference, and confirmation', () => {
  assert.equal(validateNewPassword('', '', ''), 'Enter a new password.');
  assert.equal(validateNewPassword('oldPassword1', 'short', 'short'), 'Use at least 8 characters with one letter and one number.');
  assert.equal(validateNewPassword('oldPassword1', 'allletters', 'allletters'), 'Use at least 8 characters with one letter and one number.');
  assert.equal(validateNewPassword('oldPassword1', 'oldPassword1', 'oldPassword1'), 'Your new password must differ from your current password.');
  assert.equal(validateNewPassword('oldPassword1', 'newPassword1', 'newPassword2'), 'New passwords do not match.');
  assert.equal(validateNewPassword('oldPassword1', 'newPassword1', 'newPassword1'), '');
});

test('provider detection identifies Google-only and email-password users', () => {
  assert.equal(isEmailPasswordUser({ providerData: [{ providerId: 'google.com' }] }), false);
  assert.equal(isEmailPasswordUser({ providerData: [{ providerId: 'password' }] }), true);
  assert.equal(GOOGLE_ONLY_PASSWORD_MESSAGE.includes('Google sign-in'), true);
});

test('cooldown and Firebase error mappings are friendly', () => {
  assert.equal(cooldownRemainingSeconds(100_000 + PASSWORD_RESET_COOLDOWN_SECONDS * 1000, 100_000), 60);
  assert.equal(cooldownRemainingSeconds(100_000, 100_001), 0);
  assert.equal(friendlyPasswordError({ code: 'auth/wrong-password' }), 'Current password is incorrect.');
  assert.equal(friendlyPasswordError({ code: 'auth/requires-recent-login' }), 'Please sign in again, then retry.');
  assert.equal(friendlyPasswordError({ code: 'auth/too-many-requests' }), 'Too many attempts. Try again later.');
});

test('change password reauthenticates before updating', async () => {
  const calls = [];
  await changePassword({
    user: { uid: 'u1' },
    currentPassword: 'oldPassword1',
    newPassword: 'newPassword1',
    reauthenticate: async () => calls.push('reauthenticate'),
    update: async () => calls.push('update'),
  });
  assert.deepEqual(calls, ['reauthenticate', 'update']);
});
