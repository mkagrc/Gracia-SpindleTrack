export const STATUS_FLOW = ['PENDING', 'WASHING', 'DRYING', 'FOLDING', 'READY', 'CLAIMED'];
export const ANIMATE_READY = true;

export const STATUS_UI = {
  PENDING: { title: 'Order received', index: 0, label: 'Pending' },
  WASHING: { title: 'Being washed', index: 1, label: 'Washing' },
  DRYING: { title: 'Drying', index: 2, label: 'Drying' },
  FOLDING: { title: 'Being folded', index: 3, label: 'Folding' },
  READY: { title: 'Ready for pickup', index: 4, label: 'Ready' },
  CLAIMED: { title: 'Claimed', index: 5, label: 'Claimed' },
  CANCELLED: { title: 'Cancelled', index: -1, label: 'Cancelled' },
};

/**
 * The API still emits RECEIVED for the first laundry stage.
 * Keep the stored status untouched and translate it for the dashboard UI.
 */
export function normalizeOrderStatus(status) {
  const value = String(status || '').toUpperCase();
  if (value === 'RECEIVED') return 'PENDING';
  if (STATUS_UI[value]) return value;
  if (value) console.warn(`[SpindleTrack] Unknown order status "${status}" — showing it as Pending.`);
  return 'PENDING';
}

export function orderStatusUi(status) {
  return STATUS_UI[normalizeOrderStatus(status)];
}

export function isCancelledStatus(status) {
  return normalizeOrderStatus(status) === 'CANCELLED';
}

export function isClaimedStatus(status) {
  return normalizeOrderStatus(status) === 'CLAIMED';
}

export function getStatusIndex(status) {
  const value = String(status || '').toUpperCase();
  if (value === 'CANCELLED') return -1;
  const index = STATUS_FLOW.indexOf(value === 'RECEIVED' ? 'PENDING' : value);
  if (index === -1) {
    if (value) console.warn(`[SpindleTrack] Unknown order status "${status}" — showing it as Pending.`);
    return 0;
  }
  return index;
}

export function getStepState(stepIndex, currentIndex) {
  if (currentIndex < 0) return 'idle';
  if (currentIndex >= STATUS_FLOW.length - 1) return 'completed';
  if (stepIndex < currentIndex) return 'completed';
  if (stepIndex === currentIndex) return 'current';
  return 'upcoming';
}

export function isAnimating(stepIndex, currentIndex) {
  if (currentIndex < 0) return false;
  if (currentIndex >= STATUS_FLOW.length - 1) return false;
  if (stepIndex !== currentIndex) return false;
  if (STATUS_FLOW[stepIndex] === 'READY' && !ANIMATE_READY) return false;
  return true;
}

export function isConnectorAnimating(index, currentIndex) {
  return index < STATUS_FLOW.length - 1 && isAnimating(index, currentIndex);
}
