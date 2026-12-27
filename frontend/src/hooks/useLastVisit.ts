import { useEffect, useState } from 'react';

export const LAST_VISIT_KEY = 'rbi.lastVisit';
/** How long someone stays on the page before it counts as seen. */
export const SEEN_AFTER_MS = 5000;

function read(): string | undefined {
  try {
    const v = window.localStorage.getItem(LAST_VISIT_KEY);
    return v && !Number.isNaN(Date.parse(v)) ? v : undefined;
  } catch {
    return undefined; // storage blocked: every visit is a first visit
  }
}

function write(now: Date) {
  try { window.localStorage.setItem(LAST_VISIT_KEY, now.toISOString()); } catch { /* storage blocked */ }
}

/**
 * When this browser last saw the page, read once and kept for the whole visit, so the list doesn't empty
 * while it is being read. The new time is saved after a few seconds on the page, or when the visitor leaves it.
 * It stays in this browser and is never sent to the server. Undefined on a first visit.
 */
export function useLastVisit(): string | undefined {
  const [last] = useState(read);
  useEffect(() => {
    const save = () => write(new Date());
    const timer = window.setTimeout(save, SEEN_AFTER_MS);
    window.addEventListener('pagehide', save);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener('pagehide', save);
      save();
    };
  }, []);
  return last;
}
