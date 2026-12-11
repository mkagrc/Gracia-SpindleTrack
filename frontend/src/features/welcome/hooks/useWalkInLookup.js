import { useCallback, useEffect, useRef, useState } from 'react';
import api, { apiErrorMessage } from '@shared/services/api.js';
import { normalizeLookupCode, normalizeLookupMobile } from '@features/welcome/utils/publicOrderLookup.js';
import { clearPublicLookupCredentials, readPublicLookupCredentials, writePublicLookupCredentials } from '@shared/services/publicLookupSession.js';
import { normalizePublicOrderLookup } from '@shared/utils/orderPageData.js';
import { shouldPoll } from '@features/welcome/utils/walkInTracker.js';

const NOT_FOUND_MESSAGE = 'Order could not be found. Check the order code and mobile number.';

function sessionStorageOrNull() {
  try { return typeof window === 'undefined' ? null : window.sessionStorage; }
  catch { return null; }
}

function tabHidden() {
  return typeof document !== 'undefined' && document.visibilityState !== 'visible';
}

export default function useWalkInLookup({ pollIntervalMs = 30_000 } = {}) {
  const initial = useRef(readPublicLookupCredentials(sessionStorageOrNull())).current;
  const [orderCode, setOrderCode] = useState(initial?.orderCode || '');
  const [mobile, setMobile] = useState(initial?.mobile || '');
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [refreshError, setRefreshError] = useState('');
  const [lastUpdated, setLastUpdated] = useState(null);
  const credentialsRef = useRef(initial);
  const resultRef = useRef(null);
  const inFlight = useRef(false);
  const requestToken = useRef(0);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  const lookup = useCallback(async (code, phone, { persist = true, quiet = false } = {}) => {
    if (inFlight.current) return false;
    const credentials = { orderCode: String(code || '').trim(), mobile: String(phone || '').trim() };
    if (!credentials.orderCode || !credentials.mobile) return false;
    if (persist) {
      credentialsRef.current = credentials;
      writePublicLookupCredentials(sessionStorageOrNull(), credentials);
    }
    inFlight.current = true;
    const token = requestToken.current;
    if (!quiet) {
      setBusy(true);
      setError('');
      setRefreshError('');
    }
    try {
      const { data } = await api.get('/api/public/orders/lookup', {
        params: {
          orderCode: normalizeLookupCode(credentials.orderCode),
          mobile: normalizeLookupMobile(credentials.mobile),
        },
      });
      if (!mounted.current || token !== requestToken.current) return false;
      const nextResult = normalizePublicOrderLookup(data);
      resultRef.current = nextResult;
      setResult(nextResult);
      setLastUpdated(Date.now());
      setError('');
      setRefreshError('');
      return true;
    } catch (reason) {
      if (!mounted.current || token !== requestToken.current) return false;
      if (quiet && resultRef.current) setRefreshError('Could not refresh. Retrying.');
      else setError(apiErrorMessage(reason, NOT_FOUND_MESSAGE));
      return false;
    } finally {
      inFlight.current = false;
      if (mounted.current && !quiet) setBusy(false);
    }
  }, []);

  const refreshStored = useCallback(() => {
    const saved = credentialsRef.current || readPublicLookupCredentials(sessionStorageOrNull());
    if (!saved) return;
    void lookup(saved.orderCode, saved.mobile, { persist: false, quiet: true });
  }, [lookup]);

  useEffect(() => {
    if (!credentialsRef.current) return;
    refreshStored();
  }, [refreshStored]);

  const currentStage = result?.currentStage || null;

  useEffect(() => {
    if (!shouldPoll({ currentStage }, false)) return undefined;
    const timer = window.setInterval(() => {
      if (!tabHidden()) refreshStored();
    }, pollIntervalMs);
    const onVisibilityChange = () => {
      if (!tabHidden()) refreshStored();
    };
    if (typeof document !== 'undefined') document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      window.clearInterval(timer);
      if (typeof document !== 'undefined') document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [currentStage, pollIntervalMs, refreshStored]);

  const trackAnother = useCallback(() => {
    requestToken.current += 1;
    credentialsRef.current = null;
    resultRef.current = null;
    clearPublicLookupCredentials(sessionStorageOrNull());
    setOrderCode('');
    setMobile('');
    setResult(null);
    setError('');
    setRefreshError('');
    setLastUpdated(null);
    setBusy(false);
  }, []);

  return {
    orderCode,
    setOrderCode,
    mobile,
    setMobile,
    result,
    busy,
    error,
    refreshError,
    lastUpdated,
    lookup,
    trackAnother,
  };
}
