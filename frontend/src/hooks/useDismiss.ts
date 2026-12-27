import { useEffect, type RefObject } from 'react';

/** While `open`, Escape or a press outside `ref` calls `onDismiss`. For popovers that aren't dialogs. */
export function useDismiss(ref: RefObject<HTMLElement>, open: boolean, onDismiss: (how: 'escape' | 'outside') => void) {
  useEffect(() => {
    if (!open) return;
    const key = (e: KeyboardEvent) => { if (e.key === 'Escape') onDismiss('escape'); };
    const press = (e: PointerEvent | MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) onDismiss('outside');
    };
    document.addEventListener('keydown', key);
    document.addEventListener('mousedown', press);
    return () => { document.removeEventListener('keydown', key); document.removeEventListener('mousedown', press); };
  }, [ref, open, onDismiss]);
}
