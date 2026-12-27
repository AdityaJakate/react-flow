import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';

/**
 * Scrolls to, and moves the keyboard to, the element the address's #hash names, once it is on the page.
 * Pass whatever decides that the element is rendered (the tab, the data having loaded). A second press of a link
 * to the same hash is a new navigation, so it scrolls again. Hashes that `skip` accepts are left to their own handler.
 */
export function useScrollToHash(...ready: unknown[]) {
  useHashTarget(undefined, ...ready);
}

export function useHashTarget(skip: ((id: string) => boolean) | undefined, ...ready: unknown[]) {
  const { hash, key } = useLocation();
  useEffect(() => {
    if (!hash) return;
    const id = decodeURIComponent(hash.slice(1));
    if (skip?.(id)) return;
    const el = document.getElementById(id);
    if (!el) return;
    el.scrollIntoView?.({ block: 'start' });
    el.focus?.({ preventScroll: true });
  }, [hash, key, ...ready]);
}
