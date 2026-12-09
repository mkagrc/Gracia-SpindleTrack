import { useCallback, useEffect, useRef, useState } from 'react';
import { apiErrorMessage } from '@shared/services/api.js';
import { fetchCustomerDashboard } from '@features/customer/services/dashboardApi.js';

const POLL_MS = 30_000;

function isCancelledRequest(reason) {
  return reason?.code === 'ERR_CANCELED' || reason?.name === 'CanceledError' || reason?.name === 'AbortError';
}

export default function useCustomerDashboard(username = '') {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [hasActiveOrders, setHasActiveOrders] = useState(true);
  const requestRef = useRef(0);

  const load = useCallback(async ({ showLoading = false, signal } = {}) => {
    const requestId = ++requestRef.current;
    if (showLoading) {
      setLoading(true);
      setError('');
    }
    try {
      const next = await fetchCustomerDashboard({ username, signal });
      if (requestId !== requestRef.current) return;
      setData(next);
      setError('');
      setHasActiveOrders((next?.activeCount || 0) > 0);
    } catch (reason) {
      if (isCancelledRequest(reason) || requestId !== requestRef.current) return;
      setError(apiErrorMessage(reason, 'We couldn\'t load your dashboard.'));
    } finally {
      if (requestId === requestRef.current) setLoading(false);
    }
  }, [username]);

  useEffect(() => {
    const controller = new AbortController();
    void load({ showLoading: true, signal: controller.signal });
    return () => controller.abort();
  }, [load]);

  useEffect(() => {
    if (!hasActiveOrders || typeof window === 'undefined') return undefined;
    const controller = new AbortController();
    const refreshVisible = () => {
      if (typeof document !== 'undefined' && document.visibilityState !== 'visible') return;
      void load({ signal: controller.signal });
    };
    const timer = window.setInterval(refreshVisible, POLL_MS);
    document.addEventListener('visibilitychange', refreshVisible);

    return () => {
      controller.abort();
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', refreshVisible);
    };
  }, [load, hasActiveOrders]);

  const refetch = useCallback(({ silent = true } = {}) => load({ showLoading: !silent }), [load]);

  return { data, loading, error, refetch };
}
