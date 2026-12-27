import { useCallback, useId, useRef, useState } from 'react';

/**
 * A button that shows and hides a part of the page (a menu, a form). The button says whether it is open and
 * which part it controls; closing can send the keyboard back to the button.
 */
export function useDisclosure(initial = false) {
  const [open, setOpen] = useState(initial);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const panelId = useId();
  const toggle = useCallback(() => setOpen((o) => !o), []);
  const close = useCallback((returnFocus = true) => {
    setOpen(false);
    if (returnFocus) triggerRef.current?.focus();
  }, []);
  const triggerProps = { ref: triggerRef, 'aria-expanded': open, 'aria-controls': panelId, onClick: toggle };
  return { open, setOpen, toggle, close, panelId, triggerRef, triggerProps };
}
