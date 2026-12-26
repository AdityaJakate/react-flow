import { useCallback, useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { Button } from './Button';
import type { IconName } from './Icon';

/** How long the confirm button ignores presses after it appears, so a double click or a held key can't confirm. */
export const CONFIRM_ARM_MS = 300;

export interface ConfirmButtonProps {
  /** Ask once more before acting. When false, the first press acts. */
  ask: boolean;
  /** Can't act now (running, pending, unavailable). Closes an open confirm. */
  blocked: boolean;
  onConfirm: () => void;
  /** The line next to the confirm button that says what the second press costs. */
  warning: string;
  confirmLabel: string;
  icon?: IconName;
  'aria-label'?: string;
  children: ReactNode;
}

/**
 * A small button that, when `ask` is set, swaps itself for a warning, a confirm and a Cancel, with no dialog.
 * The confirm arms only after a short delay and ignores held keys, because focus lands on it straight away.
 * Uses aria-disabled rather than disabled so focus stays on the button while it is blocked.
 */
export function ConfirmButton({ ask, blocked, onConfirm, warning, confirmLabel, icon, children, ...rest }: ConfirmButtonProps) {
  const [confirming, setConfirming] = useState(false);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const confirmRef = useRef<HTMLButtonElement>(null);
  const rowRef = useRef<HTMLDivElement>(null);
  const armedAt = useRef(0);
  const refocus = useRef(false);
  const warningId = useId();

  const close = useCallback(() => {
    refocus.current = !!rowRef.current?.contains(document.activeElement);
    setConfirming(false);
  }, []);

  useEffect(() => { if (blocked && confirming) close(); }, [blocked, confirming, close]);

  useEffect(() => {
    if (confirming) { armedAt.current = Date.now(); confirmRef.current?.focus(); }
    else if (refocus.current) { refocus.current = false; triggerRef.current?.focus(); }
  }, [confirming]);

  const act = () => { if (!blocked) { close(); onConfirm(); } };
  const press = () => { if (!blocked) (ask ? setConfirming(true) : onConfirm()); };
  const confirm = () => { if (Date.now() - armedAt.current >= CONFIRM_ARM_MS) act(); };
  // A held key repeats keydown; stopping it keeps Enter from pressing the confirm the first press just showed.
  const ignoreRepeat = (e: KeyboardEvent) => { if (e.repeat) e.preventDefault(); };
  const cancelOnEscape = (e: KeyboardEvent) => { if (e.key === 'Escape') close(); };

  if (confirming) {
    return (
      <div ref={rowRef} className="card-actions" onKeyDown={cancelOnEscape}>
        <span id={warningId} className="muted small">{warning}</span>
        <Button ref={confirmRef} size="sm" variant="primary" icon={icon} aria-describedby={warningId}
                aria-disabled={blocked} onKeyDown={ignoreRepeat} onClick={confirm}>{confirmLabel}</Button>
        <Button size="sm" variant="ghost" onClick={close}>Cancel</Button>
      </div>
    );
  }
  return <Button ref={triggerRef} size="sm" icon={icon} aria-disabled={blocked} onClick={press} {...rest}>{children}</Button>;
}
