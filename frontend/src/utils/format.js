const peso = new Intl.NumberFormat('en-PH', {
  style: 'currency',
  currency: 'PHP',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

export function formatCurrencyPHP(value) {
  const amount = Number(value);
  return peso.format(Number.isFinite(amount) ? amount : 0);
}

export function initials(name, email = '') {
  const source = String(name || email || 'Account').replace(/\s+/g, '');
  return source.slice(0, 2).toUpperCase() || 'CU';
}

export function compactCount(value) {
  const count = Number(value);
  if (!Number.isFinite(count) || count < 0) return '0';
  return count > 99 ? '99+' : String(Math.round(count));
}
