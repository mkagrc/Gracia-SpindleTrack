import api from '@shared/services/api.js';

export const ACCOUNT_POLL_INTERVAL_MS = 60_000;
const MIN_REFRESH_GAP_MS = 1_000;
const ENDPOINTS = {
  notifications: '/api/me/notifications',
  invitations: '/api/me/invitations',
};

const subscribers = new Map(Object.keys(ENDPOINTS).map((key) => [key, new Set()]));
const inFlight = new Map();
const lastCompletedAt = new Map();
const lastData = new Map();
let timer = null;

const isVisible = () => typeof document === 'undefined' || document.visibilityState === 'visible';

function emit(key, data) {
  lastData.set(key, data);
  subscribers.get(key).forEach((listener) => listener(data));
}

function refresh(key, { force = false } = {}) {
  if (!subscribers.get(key)?.size) return Promise.resolve();
  const pending = inFlight.get(key);
  if (pending) return pending;
  if (!force && Date.now() - (lastCompletedAt.get(key) ?? 0) < MIN_REFRESH_GAP_MS) return Promise.resolve();
  const request = api.get(ENDPOINTS[key])
    .then(({ data }) => {
      lastCompletedAt.set(key, Date.now());
      emit(key, Array.isArray(data) ? data : []);
    })
    .catch(() => { /* Keep the last known list during transient failures. */ })
    .finally(() => inFlight.delete(key));
  inFlight.set(key, request);
  return request;
}

function refreshActive() {
  if (!isVisible()) return;
  subscribers.forEach((listeners, key) => {
    if (listeners.size) void refresh(key);
  });
}

function startPolling() {
  if (timer !== null) return;
  timer = window.setInterval(refreshActive, ACCOUNT_POLL_INTERVAL_MS);
  window.addEventListener('focus', refreshActive);
  document.addEventListener('visibilitychange', refreshActive);
}

function stopPollingIfIdle() {
  if ([...subscribers.values()].some((listeners) => listeners.size)) return;
  window.clearInterval(timer);
  timer = null;
  window.removeEventListener('focus', refreshActive);
  document.removeEventListener('visibilitychange', refreshActive);
}

export function subscribeToAccountFeed(key, listener) {
  const listeners = subscribers.get(key);
  if (!listeners) throw new Error(`Unknown account feed: ${key}`);
  listeners.add(listener);
  startPolling();
  if (lastData.has(key)) listener(lastData.get(key));
  if (isVisible()) void refresh(key);
  return () => {
    listeners.delete(listener);
    stopPollingIfIdle();
  };
}

export function refreshAccountFeed(key) {
  return refresh(key, { force: true });
}
