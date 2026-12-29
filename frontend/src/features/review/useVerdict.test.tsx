import type { ReactNode } from 'react';
import { act, renderHook, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi } from '../../api/admin';
import { reviewItem } from '../../test/reviewFixtures';
import { reviewKeys } from './useReviewMutation';
import { refreshAfterVerdict, useVerdict } from './useVerdict';

afterEach(() => vi.restoreAllMocks());

/** A cache that already holds the open duty and another duty (one a merge retired), each with its history. */
function seeded() {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  for (const c of ['a', 'c']) {
    qc.setQueryData(reviewKeys.item(c), reviewItem({ code: c }));
    qc.setQueryData(reviewKeys.history(c), { code: c, items: [] });
  }
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={qc}>{children}</QueryClientProvider>;
  const stale = (c: string) => [qc.getQueryState(reviewKeys.item(c))?.isInvalidated, qc.getQueryState(reviewKeys.history(c))?.isInvalidated];
  return { qc, wrapper, stale };
}

it('after a failed second check, refreshes every cached duty and history: a merge undone brings back duties it names only in its message', async () => {
  const { wrapper, stale } = seeded();
  vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'second_check_fail', created: [], retired: [],
    message: 'Second check failed: the merge is undone, and c are back, to check.' });
  const { result } = renderHook(() => useVerdict(reviewItem({ code: 'a' }), () => {}), { wrapper });
  await act(() => result.current.mutateAsync({ verdict: 'second_check_fail', reasonCode: 'other', note: 'Not the same duty.' }));
  await waitFor(() => expect(stale('c')).toEqual([true, true]));
  expect(stale('a')).toEqual([true, true]);
});

it('after any other verdict, refreshes only the duties the result names', async () => {
  const { wrapper, stale } = seeded();
  vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'second_check_pass', created: [], retired: [] });
  const { result } = renderHook(() => useVerdict(reviewItem({ code: 'a' }), () => {}), { wrapper });
  await act(() => result.current.mutateAsync({ verdict: 'second_check_pass' }));
  await waitFor(() => expect(stale('a')).toEqual([true, true]));
  expect(stale('c')).toEqual([false, false]);
});

it('refreshes every duty on request, and named duties otherwise', async () => {
  const { qc, stale } = seeded();
  await refreshAfterVerdict(qc, ['a'], 'md-1');
  expect(stale('c')).toEqual([false, false]);
  await refreshAfterVerdict(qc, [], 'md-1', true);
  expect(stale('c')).toEqual([true, true]);
});
