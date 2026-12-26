import { useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import type { ReviewCoverage } from '../../api/types';

/** How much of each entity type's register an editor has checked, and the editor's targets. */
export function useReviewCoverage() {
  const q = useQuery({ queryKey: ['review-coverage'], queryFn: api.reviewCoverage, staleTime: 600_000 });
  const byType = useMemo(() => new Map<string, ReviewCoverage>((q.data ?? []).map((r) => [r.entityType, r])), [q.data]);
  return { ...q, byType };
}
