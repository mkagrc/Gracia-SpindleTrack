import { useEffect, useRef, useState } from 'react';
import api from '@shared/services/api.js';
import { PAYMENT_SYNC_MAX_DURATION_MS, nextPollDelay, shouldPollPayment } from '@features/payment/services/paymentSync.js';

export default function usePaymentSync({ orders, syncUrl, enabled = true, onPaid }) {
  const pendingOrders = (Array.isArray(orders) ? orders : orders ? [orders] : []).filter(shouldPollPayment);
  const pendingKey = pendingOrders.map((order) => order?.id).filter(Boolean).sort().join('|');
  const [syncExpired, setSyncExpired] = useState(false);
  const pendingRef = useRef(pendingOrders);
  pendingRef.current = pendingOrders;
  const syncUrlRef = useRef(syncUrl);
  syncUrlRef.current = syncUrl;
  const onPaidRef = useRef(onPaid);
  onPaidRef.current = onPaid;

  useEffect(() => {
    if (!pendingKey || !enabled || syncExpired) return undefined;
    let active = true;
    let timer = null;
    let failures = 0;
    const startedAt = Date.now();
    const ids = pendingKey.split('|');

    const schedule = () => {
      if (!active) return;
      if (Date.now() - startedAt >= PAYMENT_SYNC_MAX_DURATION_MS) {
        active = false;
        setSyncExpired(true);
        return;
      }
      timer = window.setTimeout(run, nextPollDelay(failures));
    };

    const run = async () => {
      if (!active) return;
      timer = null;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      let paid = null;
      let failed = false;
      for (const id of ids) {
        const current = pendingRef.current.find((order) => order?.id === id);
        if (!current) continue;
        const url = typeof syncUrlRef.current === 'function'
          ? syncUrlRef.current(current, id)
          : syncUrlRef.current;
        if (!url) continue;
        try {
          const { data } = await api.post(url, {});
          if (!active) return;
          if (data?.paymentStatus === 'PAID') { paid = data; break; }
        } catch {
          failed = true;
        }
      }
      if (!active) return;
      failures = failed ? failures + 1 : 0;
      if (paid) {
        active = false;
        onPaidRef.current?.(paid);
        return;
      }
      schedule();
    };

    const onVisibilityChange = () => {
      if (typeof document === 'undefined') return;
      if (document.visibilityState === 'visible' && active) {
        if (timer) { window.clearTimeout(timer); timer = null; }
        void run();
      } else if (document.visibilityState === 'hidden' && timer) {
        window.clearTimeout(timer);
        timer = null;
      }
    };

    document.addEventListener('visibilitychange', onVisibilityChange);
    void run();
    return () => {
      active = false;
      if (timer) window.clearTimeout(timer);
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [pendingKey, enabled, syncExpired]);

  return { syncExpired, refreshPaymentSync: () => setSyncExpired(false) };
}
