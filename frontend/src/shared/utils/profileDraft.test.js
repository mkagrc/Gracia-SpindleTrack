import assert from 'node:assert/strict';
import test from 'node:test';
import { validateProfileDraft } from './profileDraft.js';
import { PHILIPPINE_MOBILE_MESSAGE } from './philippineMobile.js';

const validSignup = {
  fullName: 'Maria Santos',
  mobileNumber: '+63 917 123 4567',
  address: 'Poblacion, Consolacion, Cebu',
  requireMobile: true,
  requireAddress: true,
};

test('accepts a complete signup draft', () => {
  assert.equal(validateProfileDraft(validSignup), '');
});

test('requires a name', () => {
  assert.equal(validateProfileDraft({ ...validSignup, fullName: '  ' }), 'Full name is required.');
});

test('signup requires phone and address without asking for a pin', () => {
  assert.equal(validateProfileDraft({ ...validSignup, mobileNumber: '' }), 'Mobile number is required.');
  assert.equal(validateProfileDraft({ ...validSignup, address: '' }), 'Address is required.');
});

test('rejects non-Philippine phone numbers and pins outside the Philippines', () => {
  assert.equal(validateProfileDraft({ ...validSignup, mobileNumber: '12345' }), PHILIPPINE_MOBILE_MESSAGE);
  assert.equal(
    validateProfileDraft({ ...validSignup, latitude: 51.5, longitude: -0.12 }),
    'Choose a pin inside the Philippines.',
  );
});

test('profile editing allows blank optional fields but keeps coordinates paired', () => {
  assert.equal(validateProfileDraft({ fullName: 'Maria', mobileNumber: '', address: '' }), '');
  assert.equal(
    validateProfileDraft({ fullName: 'Maria', mobileNumber: '', address: '', latitude: 10.3, longitude: null }),
    'Choose your location on the map.',
  );
});
