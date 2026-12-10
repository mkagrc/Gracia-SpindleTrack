import assert from 'node:assert/strict';
import test from 'node:test';
import {
  clearPendingProfile,
  readPendingProfile,
  savePendingProfile,
} from './pendingProfile.js';

function memoryStorage() {
  const data = new Map();
  return {
    setItem: (key, value) => data.set(key, String(value)),
    getItem: (key) => (data.has(key) ? data.get(key) : null),
    removeItem: (key) => data.delete(key),
  };
}

test('saves, reads, and clears a pending signup profile per uid', () => {
  const storage = memoryStorage();
  const profile = { fullName: 'Maria Santos', mobileNumber: '09171234567', address: 'Cebu', latitude: 10.3, longitude: 123.9 };
  savePendingProfile('uid-1', profile, storage);
  assert.deepEqual(readPendingProfile('uid-1', storage), profile);
  assert.equal(readPendingProfile('uid-2', storage), null);
  clearPendingProfile('uid-1', storage);
  assert.equal(readPendingProfile('uid-1', storage), null);
});

test('ignores corrupt or missing entries and storage failures', () => {
  const storage = memoryStorage();
  storage.setItem('spindletrack.pendingProfile.uid-3', 'not json');
  assert.equal(readPendingProfile('uid-3', storage), null);

  const broken = {
    setItem: () => { throw new Error('quota'); },
    getItem: () => { throw new Error('blocked'); },
    removeItem: () => { throw new Error('blocked'); },
  };
  assert.doesNotThrow(() => savePendingProfile('uid-4', { fullName: 'X' }, broken));
  assert.equal(readPendingProfile('uid-4', broken), null);
  assert.doesNotThrow(() => clearPendingProfile('uid-4', broken));
});
