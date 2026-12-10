import { deleteObject, getDownloadURL, ref, uploadBytes } from 'firebase/storage';
import { storage } from '@shared/services/firebase.js';
import {
  PROFILE_PHOTO_COMPRESSED_MESSAGE,
  PROFILE_PHOTO_MAX_BYTES,
  profilePhotoStoragePath,
} from '@shared/utils/profilePhoto.js';

function requireStorage() {
  if (!storage) throw new Error('Photo storage is not configured for this build.');
  return storage;
}

/** Uploads the compressed square to users/{uid}/profile-photo and returns its URL. */
export async function uploadProfilePhoto(uid, blob) {
  if (!blob) throw new Error(PROFILE_PHOTO_COMPRESSED_MESSAGE);
  if (blob.size > PROFILE_PHOTO_MAX_BYTES) throw new Error(PROFILE_PHOTO_COMPRESSED_MESSAGE);
  const storageRef = ref(requireStorage(), profilePhotoStoragePath(uid));
  await uploadBytes(storageRef, blob, {
    contentType: blob.type || 'image/webp',
    cacheControl: 'public,max-age=300',
  });
  return getDownloadURL(storageRef);
}

/** Deletes the user's stored photo; a missing object is treated as already removed. */
export async function deleteProfilePhoto(uid) {
  if (!storage) return;
  try {
    await deleteObject(ref(storage, profilePhotoStoragePath(uid)));
  } catch (reason) {
    if (reason?.code !== 'storage/object-not-found') throw reason;
  }
}
