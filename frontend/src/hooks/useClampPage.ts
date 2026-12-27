import { useEffect, useRef } from 'react';

/**
 * A server-paged list whose page came back empty because it is past the end, as after the last row of the last page
 * left it: goes to the last page that has rows (the first, when none do). `loaded` is false while the list shows an
 * earlier page's rows as a placeholder.
 */
export function useClampPage({ loaded, empty, page, total, size, onPage }:
  { loaded: boolean; empty: boolean; page: number; total: number; size: number; onPage: (page: number) => void }) {
  const last = Math.max(0, Math.ceil(total / size) - 1);
  const clampTo = loaded && empty && page > last ? last : undefined;
  // onPage is a new function each render; only a new target moves the page.
  const go = useRef(onPage);
  go.current = onPage;
  useEffect(() => { if (clampTo !== undefined) go.current(clampTo); }, [clampTo, page]);
}
