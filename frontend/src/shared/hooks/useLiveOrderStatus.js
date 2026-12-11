import { useEffect, useRef, useState } from 'react';
import { onValue, ref as databaseRef } from 'firebase/database';
import { database as defaultDatabase } from '@shared/services/firebase.js';
import { createOrderStatusChangeTracker, subscribeOrderStatuses } from '@shared/services/orderStatusRealtime.js';

/**
 * Subscribes to the live stage and payment status of the visible order ids only.
 * onChange fires once when a stage changes (immediately) or when the payment
 * status changes (debounced to at most one refresh per second), not on the
 * first snapshot. Returns the live stages map for applyLiveStages.
 */
export default function useLiveOrderStatus(orderIds, { enabled = true, onChange } = {}) {
  const [stages, setStages] = useState({});
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;
  const warnedRef = useRef(false);
  const key = [...new Set((Array.isArray(orderIds) ? orderIds : []).filter(Boolean).map(String))].sort().join('|');

  useEffect(() => {
    warnedRef.current = false;
    if (!enabled || !key) {
      setStages((current) => (Object.keys(current).length ? {} : current));
      return undefined;
    }
    setStages({});
    const tracker = createOrderStatusChangeTracker({
      onChange: (entry) => onChangeRef.current?.(entry.orderId, entry),
    });
    const unsubscribe = subscribeOrderStatuses({
      orderIds: key.split('|'),
      database: defaultDatabase,
      ref: databaseRef,
      subscribe: onValue,
      onOrderStatus: (orderId, value) => {
        if (value.stage) {
          setStages((current) => (current[orderId] === value.stage ? current : { ...current, [orderId]: value.stage }));
        }
        tracker.observe(orderId, value);
      },
      onError: (orderId, error) => {
        if (warnedRef.current) return;
        const denied = error?.code === 'PERMISSION_DENIED' || /permission[_ ]denied/i.test(error?.message || '');
        if (!denied) return;
        warnedRef.current = true;
        console.warn('Live order status is not readable; showing the API status instead.');
      },
    });
    return () => {
      unsubscribe();
      tracker.dispose();
    };
  }, [enabled, key]);

  return stages;
}
