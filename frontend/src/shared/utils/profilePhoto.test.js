import assert from 'node:assert/strict';
import test from 'node:test';
import {
  PROFILE_PHOTO_SIZE_MESSAGE,
  PROFILE_PHOTO_TYPE_MESSAGE,
  profilePhotoStoragePath,
  validateProfilePhotoFile,
} from './profilePhoto.js';

test('accepts JPG, PNG, and WebP images within the source limit', () => {
  for (const type of ['image/jpeg', 'image/png', 'image/webp']) {
    assert.equal(validateProfilePhotoFile({ type, size: 1024 }), '');
  }
});

test('rejects non-images and oversized sources', () => {
  assert.equal(validateProfilePhotoFile({ type: 'application/pdf', size: 10 }), PROFILE_PHOTO_TYPE_MESSAGE);
  assert.equal(validateProfilePhotoFile({ type: 'image/gif', size: 10 }), PROFILE_PHOTO_TYPE_MESSAGE);
  assert.equal(
    validateProfilePhotoFile({ type: 'image/jpeg', size: 11 * 1024 * 1024 }),
    PROFILE_PHOTO_SIZE_MESSAGE,
  );
  assert.equal(validateProfilePhotoFile(null), 'Choose an image first.');
});

test('stores each photo at the user-scoped path used by the Storage rules', () => {
  assert.equal(profilePhotoStoragePath('uid-1'), 'users/uid-1/profile-photo');
});
