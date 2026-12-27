import { useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { CHANGES_LIMIT, api } from '../../api/client';
import type { DocumentSummary } from '../../api/types';
import { useProfile } from '../profile/profile';
import { useScope } from '../scope/scope';
import { changesByDocument, sinceInstant, type DocumentChanges, type Since } from './overview';

export type RegisterChanges = {
  rows: DocumentChanges[];
  loading: boolean;
  failed: boolean;
  /** The feed stopped at its limit, so older changes in the period are not counted. */
  truncated: boolean;
};

/**
 * What the register gained, changed and lost since the period started, one row per document, in one request for the
 * whole site. "Applies to me" asks with the profile, so the server keeps only the documents that apply.
 */
export function useRegisterChanges(since: Since, docs: DocumentSummary[] | undefined): RegisterChanges {
  const { profile } = useProfile();
  const { mine } = useScope();
  const asked = mine ? profile : undefined;
  const from = sinceInstant(since);
  const q = useQuery({ queryKey: ['changes', from, asked], queryFn: () => api.changes(from, asked), staleTime: 300_000 });
  const titles = useMemo(() => new Map((docs ?? []).map((d) => [d.code, d.shortTitle ?? d.title])), [docs]);
  const rows = useMemo(() => changesByDocument(q.data ?? [], since, (code) => titles.get(code)), [q.data, since, titles]);
  return { rows, loading: q.isLoading, failed: !!q.error, truncated: (q.data?.length ?? 0) >= CHANGES_LIMIT };
}
