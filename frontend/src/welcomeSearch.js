/**
 * Targets for the public welcome page search area.
 * Both point at the existing shop directory route (/shops); the directory
 * reads these query params and reuses its existing nearby-shop search.
 */
export function shopSearchTarget(municipality = '') {
  const trimmed = String(municipality || '').trim();
  if (!trimmed) return '/shops';
  return `/shops?${new URLSearchParams({ municipality: trimmed })}`;
}

export function nearMeShopTarget() {
  return '/shops?near=1';
}
