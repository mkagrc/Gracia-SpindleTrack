import assert from 'node:assert/strict';
import test from 'node:test';
import { groupServicesByCategory, OTHER_SERVICE_CATEGORY, serviceUnitLabel } from './shopDetail.js';

test('groupServicesByCategory groups services by category and keeps first-appearance order', () => {
  const groups = groupServicesByCategory([
    { name: 'Wash and fold', category: 'Wash-Dry-Fold' },
    { name: 'Full service', category: 'Full service' },
    { name: 'Comforter', category: 'Wash-Dry-Fold' },
    { name: 'Ironing', category: 'Full service' },
  ]);
  assert.deepEqual(groups.map((group) => group.category), ['Wash-Dry-Fold', 'Full service']);
  assert.deepEqual(groups[0].services.map((svc) => svc.name), ['Wash and fold', 'Comforter']);
  assert.deepEqual(groups[1].services.map((svc) => svc.name), ['Full service', 'Ironing']);
});

test('groupServicesByCategory excludes inactive services', () => {
  const groups = groupServicesByCategory([
    { name: 'Active', category: 'Fold', active: true },
    { name: 'Hidden', category: 'Fold', active: false },
    { name: 'Legacy', category: 'Fold' },
  ]);
  assert.deepEqual(groups, [{ category: 'Fold', services: [{ name: 'Active', category: 'Fold', active: true }, { name: 'Legacy', category: 'Fold' }] }]);
});

test('groupServicesByCategory puts missing or blank categories into Other, moved to the end', () => {
  const groups = groupServicesByCategory([
    { name: 'No category' },
    { name: 'Blank', category: '   ' },
    { name: 'Fold service', category: 'Fold' },
  ]);
  assert.deepEqual(groups.map((group) => group.category), ['Fold', OTHER_SERVICE_CATEGORY]);
  assert.deepEqual(groups[1].services.map((svc) => svc.name), ['No category', 'Blank']);
});

test('groupServicesByCategory returns no groups for empty or invalid input', () => {
  assert.deepEqual(groupServicesByCategory([]), []);
  assert.deepEqual(groupServicesByCategory(null), []);
  assert.deepEqual(groupServicesByCategory(undefined), []);
});

test('serviceUnitLabel follows the billing type', () => {
  assert.equal(serviceUnitLabel({ billingType: 'PER_LOAD' }), 'per load');
  assert.equal(serviceUnitLabel({ billingType: 'PER_KG' }), 'per kg');
  assert.equal(serviceUnitLabel({ billingType: 'PER_PIECE' }), 'per piece');
  assert.equal(serviceUnitLabel({ billingType: 'FLAT' }), 'flat rate');
  assert.equal(serviceUnitLabel({ unit: 'load' }), 'per load');
});
