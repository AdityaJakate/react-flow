import { useCallback, useEffect, useRef, useState } from 'react';

/** Copies text to the clipboard. False when the browser blocks it (no permission, not a secure page). */
export async function copyText(text: string): Promise<boolean> {
  try {
    if (!navigator.clipboard?.writeText) return false;
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}

export const COPIED_FOR_MS = 2000;

/**
 * Copy-a-link buttons that share one spoken message. `copied` is the id whose button reads "Link copied" for a
 * moment; `message` goes in one polite live region. When copying is blocked the address bar gets the link instead.
 */
export function useCopyLink() {
  const [copied, setCopied] = useState<string>();
  const [message, setMessage] = useState('');
  const timer = useRef<number>();
  useEffect(() => () => window.clearTimeout(timer.current), []);

  const copy = useCallback(async (id: string, url: string, what: string) => {
    window.clearTimeout(timer.current);
    if (await copyText(url)) {
      setCopied(id);
      setMessage(`Link copied to ${what}`);
      timer.current = window.setTimeout(() => setCopied(undefined), COPIED_FOR_MS);
    } else {
      const u = new URL(url, window.location.href);
      window.history.replaceState(window.history.state, '', `${u.pathname}${u.search}${u.hash}`);
      setCopied(undefined);
      setMessage("Couldn't copy. The link is now in the address bar.");
    }
  }, []);

  return { copied, message, copy };
}
