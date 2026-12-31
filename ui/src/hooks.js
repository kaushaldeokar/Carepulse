import { useCallback, useEffect, useRef, useState } from 'react';

/** Calls fn now and every `ms`. Returns { data, error, refresh }. */
export function usePoll(fn, ms, deps = []) {
  const [state, setState] = useState({ data: null, error: null });
  const fnRef = useRef(fn);
  fnRef.current = fn;

  const run = useCallback(async () => {
    try {
      const data = await fnRef.current();
      setState({ data, error: null });
    } catch (e) {
      setState((s) => ({ ...s, error: e.message }));
    }
  }, []);

  useEffect(() => {
    run();
    if (!ms) return undefined;
    const id = setInterval(run, ms);
    return () => clearInterval(id);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ms, run, ...deps]);

  return { ...state, refresh: run };
}

/** Re-renders every second so countdowns tick. Returns the current time in ms. */
export function useNow() {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, []);
  return now;
}
