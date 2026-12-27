import { useCallback } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { useUrlState } from '../../hooks/useUrlState';
import { useProfile } from '../profile/profile';

/** What the lists show: what applies to the visitor's entity, or everything loaded. */
export type Scope = 'mine' | 'all';
export const SCOPE_PARAM = 'scope';

/** The scope an address asks for. "mine" is the default with a profile and is never written; without one it is always "all". */
export function scopeOf(value: string | null | undefined, hasProfile: boolean): Scope {
  if (!hasProfile) return 'all';
  return value === 'all' ? 'all' : 'mine';
}

/** The in-app path `to` with the scope kept: "?scope=all" added for All, and any scope param dropped for the default. */
export function withScope(to: string, scope: Scope): string {
  const url = new URL(to, 'http://x');
  if (scope === 'all') url.searchParams.set(SCOPE_PARAM, 'all'); else url.searchParams.delete(SCOPE_PARAM);
  const search = url.searchParams.toString();
  const path = to.startsWith('#') || to.startsWith('?') ? '' : url.pathname;
  return `${path}${search ? `?${search}` : ''}${url.hash}`;
}

/** The one scope setting for Overview, Documents and Obligations, read from and written to the address. */
export function useScope() {
  const { profile } = useProfile();
  const hasProfile = !!profile?.entityType;
  const { get, set } = useUrlState();
  const scope = scopeOf(get(SCOPE_PARAM), hasProfile);
  const setScope = useCallback((s: Scope) => set({ [SCOPE_PARAM]: s === 'all' ? 'all' : undefined }), [set]);
  // Without a profile there is nothing to choose, so links carry no scope.
  const link = useCallback((to: string) => withScope(to, hasProfile ? scope : 'mine'), [scope, hasProfile]);
  return { scope, setScope, hasProfile, mine: scope === 'mine' && hasProfile, link };
}

/**
 * The register and takes-effect dates for the current scope. "All" asks without a profile, because the server
 * leaves out the duties of documents that don't apply. Documents come in both, so pages filter those themselves.
 */
export function useScopedView() {
  const { profile } = useProfile();
  const { mine } = useScope();
  const asked = mine ? profile : undefined;
  return useQuery({ queryKey: ['view', asked], queryFn: () => api.view(asked) });
}
