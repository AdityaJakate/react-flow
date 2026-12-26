import { useEffect } from 'react';
import { useLocation } from 'react-router-dom';

/**
 * Scrolls to, and moves the keyboard to, the element the address's #hash names, once it is on the page.
 * Pass whatever decides that the element is rendered (the tab, the data having loaded).
 */
export function useScrollToHash(...ready: unknown[]) {
  const { hash } = useLocation();
  useEffect(() => {
    if (!hash) return;
    const el = document.getElementById(decodeURIComponent(hash.slice(1)));
    if (!el) return;
    el.scrollIntoView?.({ block: 'start' });
    el.focus?.({ preventScroll: true });
  }, [hash, ...ready]);
}
