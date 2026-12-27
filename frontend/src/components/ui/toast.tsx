import { useEffect, useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { ToastContainer, toast, type Id, type TypeOptions } from 'react-toastify';
import { Button } from './Button';
import { CONFIRM_ARM_MS } from './ConfirmButton';
import { Icon, type IconName } from './Icon';

const ICONS: Partial<Record<TypeOptions, IconName>> = { success: 'check', error: 'x', info: 'flag', warning: 'flag', default: 'flag' };

function CloseToast({ onClose }: { onClose: () => void }) {
  return (
    <button type="button" className="Toastify__close-button toast-close" aria-label="Close" onClick={onClose}>
      <Icon name="x" size={14} />
    </button>
  );
}

/**
 * The app's one toast container. Colours come from the theme's tokens (see app.css), so the light theme
 * of react-toastify follows dark mode by itself.
 */
export function Toaster() {
  return (
    <ToastContainer position="bottom-right" newestOnTop limit={3} hideProgressBar closeOnClick={false} draggable={false}
                    pauseOnHover pauseOnFocusLoss theme="light"
                    icon={({ type }) => <Icon name={ICONS[type] ?? 'flag'} size={16} />}
                    closeButton={({ closeToast }) => <CloseToast onClose={() => closeToast()} />} />
  );
}

function ToastText({ title, body }: { title: string; body?: ReactNode }) {
  return <div><p className="toast-title">{title}</p>{body && <div className="toast-body">{body}</div>}</div>;
}

const SHORT_MS = 5_000;
const LONG_MS = 10_000;

/**
 * Success and info toasts open now. A confirm toast may close these to make room; errors are left for the editor to
 * read.
 */
const quiet = new Set<Id>();

/** Success and info are polite and close after 5 s; errors interrupt and stay 10 s. Both pause on hover and focus. */
function show(type: 'success' | 'error' | 'info', title: string, body?: ReactNode): Id {
  const isError = type === 'error';
  const id: Id = toast(<ToastText title={title} body={body} />, {
    type, role: isError ? 'alert' : 'status', autoClose: isError ? LONG_MS : SHORT_MS,
    onClose: isError ? undefined : () => quiet.delete(id),
  });
  if (!isError) quiet.add(id);
  return id;
}

/** Short messages after something happened. The title is a full sentence; the body adds detail. */
export const notify = {
  success: (title: string, body?: ReactNode) => show('success', title, body),
  error: (title: string, body?: ReactNode) => show('error', title, body),
  info: (title: string) => show('info', title),
};

export type ConfirmToastOptions = {
  title: string;
  body?: ReactNode;
  confirmLabel: string;
  cancelLabel?: string;
  /** The confirm button is red: the action can't be undone. */
  danger?: boolean;
  /** Aborting closes the question and resolves false, as when the page that asked goes away. */
  signal?: AbortSignal;
};

/** The confirm toast that is open now. Only one at a time: a new one cancels the old. */
let openConfirm: { settle: (ok: boolean) => void } | undefined;

/**
 * Asks in a toast instead of the browser's confirm(). Resolves true on the confirm button, false on Cancel, the close
 * button, Escape, another confirm toast, `signal` aborting, or the toast going away by any other route. It resolves
 * once. Focus starts on Cancel, the safe choice, and goes back to where it was.
 */
export function confirmToast({ signal, ...options }: ConfirmToastOptions): Promise<boolean> {
  openConfirm?.settle(false);
  if (signal?.aborted) return Promise.resolve(false);
  // The container shows three toasts at most and queues the rest; the question the editor just asked for must show
  // now. Queued toasts go, and so do open success and info toasts; an open error stays until it is read or times out.
  toast.clearWaitingQueue();
  quiet.forEach((q) => toast.dismiss(q));
  quiet.clear();
  const returnTo = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  return new Promise((resolve) => {
    let settled = false;
    let id: Id | undefined;
    const settle = (ok: boolean) => {
      if (settled) return;
      settled = true;
      signal?.removeEventListener('abort', onAbort);
      if (openConfirm?.settle === settle) openConfirm = undefined;
      if (id !== undefined) toast.dismiss(id);
      resolve(ok);
      if (returnTo?.isConnected) returnTo.focus();
    };
    const onAbort = () => settle(false);
    signal?.addEventListener('abort', onAbort);
    openConfirm = { settle };
    id = toast(<ConfirmBody {...options} onAnswer={settle} />, {
      type: options.danger ? 'error' : 'info', icon: false, autoClose: false, closeOnClick: false,
      // The body is the dialog, with its own name and description.
      role: 'none',
      closeButton: () => <CloseToast onClose={() => settle(false)} />,
      onClose: () => settle(false),
    });
  });
}

function ConfirmBody({ title, body, confirmLabel, cancelLabel = 'Cancel', danger, onAnswer }:
  Omit<ConfirmToastOptions, 'signal'> & { onAnswer: (ok: boolean) => void }) {
  const titleId = useId();
  const bodyId = useId();
  const cancel = useRef<HTMLButtonElement>(null);
  const armedAt = useRef(Date.now());
  const mounted = useRef(false);
  useEffect(() => {
    mounted.current = true;
    armedAt.current = Date.now();
    cancel.current?.focus();
    // Escape cancels wherever focus is, as a dialog's does.
    const onEscape = (e: globalThis.KeyboardEvent) => { if (e.key === 'Escape') onAnswer(false); };
    document.addEventListener('keydown', onEscape);
    return () => {
      mounted.current = false;
      document.removeEventListener('keydown', onEscape);
      // Gone without an answer: no. Checked a moment later, because StrictMode unmounts and mounts once in development.
      setTimeout(() => { if (!mounted.current) onAnswer(false); }, 0);
    };
  }, [onAnswer]);
  // Ignores presses straight after it opens, and held keys, so the press that opened it can't also confirm it.
  const confirm = () => { if (Date.now() - armedAt.current >= CONFIRM_ARM_MS) onAnswer(true); };
  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'Escape') { e.stopPropagation(); onAnswer(false); }
    else if (e.repeat) e.preventDefault();
  };
  return (
    <div role="alertdialog" aria-labelledby={titleId} aria-describedby={body ? bodyId : undefined} onKeyDown={onKeyDown}>
      <p className="toast-title" id={titleId}>{title}</p>
      {body && <div className="toast-body" id={bodyId}>{body}</div>}
      <div className="toast-actions">
        <Button size="sm" variant={danger ? 'danger' : 'primary'} onClick={confirm}>{confirmLabel}</Button>
        <Button ref={cancel} size="sm" variant="ghost" onClick={() => onAnswer(false)}>{cancelLabel}</Button>
      </div>
    </div>
  );
}
