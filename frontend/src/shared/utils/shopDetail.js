import { billingUnit, normalizeBillingType } from './orderPricing.js';

export const OTHER_SERVICE_CATEGORY = 'Other';

export function groupServicesByCategory(services) {
  const groups = [];
  const byCategory = new Map();
  for (const service of Array.isArray(services) ? services : []) {
    if (!service || typeof service !== 'object' || service.active === false) continue;
    const raw = typeof service.category === 'string' ? service.category.trim() : '';
    const category = raw || OTHER_SERVICE_CATEGORY;
    let group = byCategory.get(category);
    if (!group) {
      group = { category, services: [] };
      byCategory.set(category, group);
      groups.push(group);
    }
    group.services.push(service);
  }
  const otherIndex = groups.findIndex((group) => group.category === OTHER_SERVICE_CATEGORY);
  if (otherIndex >= 0) groups.push(groups.splice(otherIndex, 1)[0]);
  return groups;
}

export function serviceUnitLabel(service = {}) {
  const type = normalizeBillingType(service && typeof service === 'object' ? service : {});
  return type === 'FLAT' ? 'flat rate' : `per ${billingUnit(type)}`;
}
