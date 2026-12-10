import test from 'node:test';
import assert from 'node:assert/strict';
import { authModeFromPath, passwordVisibilityLabel, welcomeAuthTarget, WELCOME_AUTH_LABEL, WELCOME_AUTH_PATH } from './welcomeAuth.js';
import { BUSINESS_TYPES, businessTypeLabel, isSupportedBusinessType } from './shopBusinessTypes.js';

test('auth form mode comes from the route so refresh keeps the same form', () => {
  assert.equal(authModeFromPath('/create-account'), 'create');
  assert.equal(authModeFromPath('/sign-in'), 'signin');
  assert.equal(authModeFromPath('/forgot-password'), 'signin');
  assert.equal(authModeFromPath(undefined), 'signin');
});

test('welcome page sends every auth call to action to sign-in first', () => {
  assert.equal(WELCOME_AUTH_PATH, '/sign-in');
  assert.equal(welcomeAuthTarget(), '/sign-in');
  assert.equal(WELCOME_AUTH_LABEL, 'Sign in');
  assert.equal(authModeFromPath(welcomeAuthTarget()), 'signin');
  assert.equal(authModeFromPath('/create-account'), 'create');
});

test('password toggle exposes a descriptive accessible label for each state', () => {
  assert.equal(passwordVisibilityLabel(false), 'Show password');
  assert.equal(passwordVisibilityLabel(true), 'Hide password');
});

test('shop business types no longer offer pickup or delivery', () => {
  assert.deepEqual(BUSINESS_TYPES.map((option) => option.value), ['SELF_SERVICE', 'FULL_SERVICE']);
  assert.equal(isSupportedBusinessType('PICKUP_DELIVERY'), false);
  assert.equal(isSupportedBusinessType('SELF_SERVICE'), true);
  assert.equal(BUSINESS_TYPES.some((option) => /pickup|delivery/i.test(option.label)), false);
  assert.equal(businessTypeLabel('PICKUP_DELIVERY'), 'Not selected');
});
