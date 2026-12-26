import { useEffect } from 'react';

export const SITE_NAME = 'RBI Simplify';

/** Cuts a long title at a word near the limit, ending in "…". */
export function shortenTitle(title: string, limit = 60): string {
  const t = title.trim();
  if (t.length <= limit) return t;
  const cut = t.lastIndexOf(' ', limit - 1);
  return `${t.slice(0, cut > limit / 2 ? cut : limit - 1).replace(/[\s,;:.–-]+$/, '')}…`;
}

/** Sets the browser tab's title to "{title} · RBI Simplify". Without a title (still loading) it leaves it as it is. */
export function usePageTitle(title?: string) {
  useEffect(() => {
    if (title) document.title = `${title} · ${SITE_NAME}`;
  }, [title]);
}
