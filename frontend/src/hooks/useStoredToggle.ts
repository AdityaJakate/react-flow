import { useCallback, useState } from 'react';

function read(key: string, fallback: boolean): boolean {
  try {
    const v = window.localStorage.getItem(key);
    return v === null ? fallback : v === 'true';
  } catch {
    return fallback; // storage blocked, e.g. private browsing with cookies off
  }
}

/** An on/off choice remembered in this browser. Works, without remembering, where storage is blocked. */
export function useStoredToggle(key: string, fallback: boolean): [boolean, (on: boolean) => void] {
  const [on, setOn] = useState(() => read(key, fallback));
  const set = useCallback((next: boolean) => {
    setOn(next);
    try { window.localStorage.setItem(key, String(next)); } catch { /* keep it for this visit only */ }
  }, [key]);
  return [on, set];
}
