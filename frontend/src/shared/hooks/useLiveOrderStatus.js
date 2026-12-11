import { useEffect, useRef, useState } from 'react';
import { onValue, ref as databaseRef } from 'firebase/database';
import { database as defaultDatabase } from '@shared/services/firebase.js';
import { subscribeOrderStatuses } from '@shared/services/orderStatusRealtime.js';

/**
 * Subscribes to the live stage of the visible order ids only. onChange fires
 * once when a stage actually changes (not on the first snapshot), so callers
 * can refresh the API data exactly once. Unsubscribes on unmount or id change.
 */
export default function useLiveOrderStatus(orderIds, { enabled = true, onChange } = {}) {
  const [stages, setStages] = useState({});
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;
  const seenRef = useRef(new Map());
  const warnedRef = useRef(false);
  const key = [...new Set((Array.isArray(orderIds) ? orderIds : []).filter(Boolean).map(String))].sort().join('|');

  useEffect(() => {
    seenRef.current = new Map();
    warnedRef.current = false;
    if (!enabled || !key) {
      setStages((current) => (Object.keys(current).length ? {} : current));
      return undefined;
    }
    setStages({});
    return subscribeOrderStatuses({
      orderIds: key.split('|'),
      database: defaultDatabase,
      ref: databaseRef,
      subscribe: onValue,
      onStage: (orderId, stage) => {
        if (!stage) return;
        setStages((current) => (current[orderId] === stage ? current : { ...current, [orderId]: stage }));
        const previous = seenRef.current.get(orderId);
        seenRef.current.set(orderId, stage);
        if (previous !== undefined && previous !== stage) onChangeRef.current?.(orderId, stage);
      },
      onError: (orderId, error) => {
        if (warnedRef.current) return;
        const denied = error?.code === 'PERMISSION_DENIED' || /permission[_ ]denied/i.test(error?.message || '');
        if (!denied) return;
        warnedRef.current = true;
        console.warn('Live order status is not readable; showing the API status instead.');
      },
    });
  }, [enabled, key]);

  return stages;
}
