import { useEffect, useRef, type RefObject } from 'react';

/** Focus is where typing goes: a text box, a select, any input, or editable text. Letters there are words, not commands. */
export function isTypingTarget(el: EventTarget | null): boolean {
  if (!(el instanceof HTMLElement)) return false;
  if (el.isContentEditable) return true;
  return el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.tagName === 'SELECT';
}

/**
 * Single-letter shortcuts for one page. They work only while the page is mounted, only when focus is inside `root` (or
 * on nothing, the page's body), never while typing in a field, and never with Ctrl, Alt, Meta or Shift held, so the
 * browser's and screen readers' own keys keep working. Keys are matched in lower case (Caps Lock still works).
 */
export function usePageShortcuts(root: RefObject<HTMLElement>, keys: Record<string, () => void>) {
  // The latest handlers, so the listener stays the same while the page re-renders.
  const latest = useRef(keys);
  latest.current = keys;
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.defaultPrevented || e.ctrlKey || e.altKey || e.metaKey || e.shiftKey || e.repeat) return;
      if (isTypingTarget(e.target)) return;
      const inPage = e.target === document.body || (e.target instanceof Node && !!root.current?.contains(e.target));
      if (!inPage) return;
      const run = latest.current[e.key.toLowerCase()];
      if (!run) return;
      e.preventDefault();
      run();
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [root]);
}
