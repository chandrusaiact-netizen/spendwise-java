import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { liveApi } from '../services/api.js';
import { useToast } from './ToastContext.jsx';

const LiveContext = createContext({ status: null, refresh: () => {} });
const EVERY = 15000;

/** While the app is open and a phone is linked, checks for new bank payments and tells the pages to reload. */
export function LiveProvider({ children }) {
  const [status, setStatus] = useState(null);
  const seen = useRef(undefined);
  const toast = useToast();
  const notify = useRef(toast);
  notify.current = toast;

  const refresh = useCallback(async () => {
    try {
      const { data } = await liveApi.status();
      const id = data.lastTransactionId ?? null;
      if (seen.current !== undefined && id && id !== seen.current) {
        notify.current.success(data.lastPayment || 'New payment added');
        window.dispatchEvent(new Event('data:live'));
      }
      seen.current = id;
      setStatus(data);
    } catch {
      /* try again on the next check */
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  const connected = status?.connected;
  useEffect(() => {
    if (!connected) return undefined;
    const check = () => document.visibilityState === 'visible' && refresh();
    const t = setInterval(check, EVERY);
    document.addEventListener('visibilitychange', check);
    return () => {
      clearInterval(t);
      document.removeEventListener('visibilitychange', check);
    };
  }, [connected, refresh]);

  return <LiveContext.Provider value={{ status, refresh }}>{children}</LiveContext.Provider>;
}

export const useLive = () => useContext(LiveContext);

/** Runs fn when a payment arrives from the bank. */
export function useOnLive(fn) {
  const latest = useRef(fn);
  latest.current = fn;
  useEffect(() => {
    const run = () => latest.current();
    window.addEventListener('data:live', run);
    return () => window.removeEventListener('data:live', run);
  }, []);
}
