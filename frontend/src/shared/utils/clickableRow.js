export const ROW_INTERACTIVE_SELECTOR = 'a,button,input,select,textarea,label,[data-row-action]';

export function isInteractiveRowTarget(target) {
  return Boolean(target && typeof target.closest === 'function' && target.closest(ROW_INTERACTIVE_SELECTOR));
}

export function isRowOpenKey(key) {
  return key === 'Enter';
}

export function shouldOpenRowFromEvent(event) {
  return !isInteractiveRowTarget(event?.target);
}
