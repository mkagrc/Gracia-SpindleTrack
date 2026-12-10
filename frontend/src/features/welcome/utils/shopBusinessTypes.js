export const BUSINESS_TYPES = [
  { value: 'SELF_SERVICE', label: 'Self-service' },
  { value: 'FULL_SERVICE', label: 'Full-service' },
];

export function businessTypeLabel(value) {
  return BUSINESS_TYPES.find((option) => option.value === value)?.label || 'Not selected';
}

export function isSupportedBusinessType(value) {
  return BUSINESS_TYPES.some((option) => option.value === value);
}
