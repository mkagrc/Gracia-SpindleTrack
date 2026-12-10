export function authModeFromPath(pathname) {
  return pathname === '/create-account' ? 'create' : 'signin';
}

export function passwordVisibilityLabel(visible) {
  return visible ? 'Hide password' : 'Show password';
}
