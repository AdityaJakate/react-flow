import { useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';

export type UrlPatch = Record<string, string | undefined>;

/** A copy of the search params with the patch applied: undefined or '' removes a key, other keys stay. */
export function patchParams(params: URLSearchParams, patch: UrlPatch): URLSearchParams {
  const next = new URLSearchParams(params);
  for (const [key, value] of Object.entries(patch)) {
    if (value === undefined || value === '') next.delete(key); else next.set(key, value);
  }
  return next;
}

/**
 * Page state kept in the address, so a link or a reload shows the same thing. Several keys change in one
 * history entry, and the entry is replaced, so Back leaves the page instead of undoing each filter.
 */
export function useUrlState() {
  const [params, setParams] = useSearchParams();
  const get = useCallback((key: string) => params.get(key) ?? undefined, [params]);
  const set = useCallback((patch: UrlPatch) => setParams((p) => patchParams(p, patch), { replace: true }), [setParams]);
  return { params, get, set };
}
