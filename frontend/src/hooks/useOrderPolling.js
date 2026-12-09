import { useEffect, useRef } from 'react';

export default function useOrderPolling(callback, { enabled = true, intervalMs = 30_000 } = {}) {
  const callbackRef = useRef(callback);
  callbackRef.current = callback;

  useEffect(() => {
    if (!enabled || typeof window === 'undefined') return undefined;
    let running = false;

    const tick = () => {
      if (document.visibilityState === 'hidden' || running) return;
      running = true;
      Promise.resolve(callbackRef.current())
        .catch(() => { /* Polling failures stay silent; manual refresh still reports errors. */ })
        .finally(() => { running = false; });
    };

    const timer = window.setInterval(tick, intervalMs);
    const onVisibilityChange = () => {
      if (document.visibilityState === 'visible') tick();
    };
    document.addEventListener('visibilitychange', onVisibilityChange);

    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [enabled, intervalMs]);
}
