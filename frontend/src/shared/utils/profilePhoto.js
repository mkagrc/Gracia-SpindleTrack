export const PROFILE_PHOTO_MAX_BYTES = 2 * 1024 * 1024;
export const PROFILE_PHOTO_SOURCE_MAX_BYTES = 10 * 1024 * 1024;
export const PROFILE_PHOTO_TYPES = Object.freeze(['image/jpeg', 'image/png', 'image/webp']);
export const PROFILE_PHOTO_TYPE_MESSAGE = 'Choose a JPG, PNG, or WebP image.';
export const PROFILE_PHOTO_SIZE_MESSAGE = 'Choose an image smaller than 10 MB.';
export const PROFILE_PHOTO_COMPRESSED_MESSAGE = 'The compressed photo must be 2 MB or smaller.';

export function validateProfilePhotoFile(file, maxBytes = PROFILE_PHOTO_SOURCE_MAX_BYTES) {
  if (!file) return 'Choose an image first.';
  if (!PROFILE_PHOTO_TYPES.includes(file.type)) return PROFILE_PHOTO_TYPE_MESSAGE;
  if (file.size > maxBytes) return PROFILE_PHOTO_SIZE_MESSAGE;
  return '';
}

/** Fixed per-user path, so replacing a photo overwrites the previous one. */
export function profilePhotoStoragePath(uid) {
  return `users/${uid}/profile-photo`;
}
