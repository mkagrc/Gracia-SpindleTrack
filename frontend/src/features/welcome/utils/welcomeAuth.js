/** Sign-in is the first auth step; sign-up is only reachable from the sign-in form. */
export const WELCOME_AUTH_PATH = '/sign-in';
export const WELCOME_AUTH_LABEL = 'Sign in';
export const PUBLIC_DIRECTORY_PATH = '/shops';
export const PUBLIC_DIRECTORY_LABEL = 'Find a shop';

export function welcomeAuthTarget() {
  return WELCOME_AUTH_PATH;
}

export function authModeFromPath(pathname) {
  return pathname === '/create-account' ? 'create' : 'signin';
}

export function passwordVisibilityLabel(visible) {
  return visible ? 'Hide password' : 'Show password';
}
