import { act, renderHook } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { FOLLOWING_KEY } from '../features/following/following';
import { useWatchlist } from './useWatchlist';

afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it('keeps what is followed in localStorage and tells every user of the list at once', () => {
  const a = renderHook(() => useWatchlist());
  const b = renderHook(() => useWatchlist());
  expect(a.result.current.available).toBe(true);
  act(() => { expect(a.result.current.follow({ kind: 'doc', value: 'md-1', label: 'KYC' }, new Date('2026-12-20T00:00:00Z'))).toBe('added'); });
  expect(b.result.current.items).toEqual([{ kind: 'doc', value: 'md-1', label: 'KYC', since: '2026-12-20T00:00:00.000Z' }]);
  expect(JSON.parse(localStorage.getItem(FOLLOWING_KEY)!)).toHaveLength(1);
  expect(b.result.current.isFollowing({ kind: 'doc', value: 'md-1' })).toBe(true);
  act(() => { expect(a.result.current.follow({ kind: 'doc', value: 'md-1', label: 'KYC' })).toBe('already'); });

  const saved = a.result.current.items[0];
  act(() => a.result.current.unfollow({ kind: 'doc', value: 'md-1' }));
  expect(b.result.current.items).toEqual([]);
  act(() => a.result.current.restore(saved));
  expect(b.result.current.items).toEqual([saved]);
});

it('hears changes another tab makes', () => {
  const { result } = renderHook(() => useWatchlist());
  act(() => {
    localStorage.setItem(FOLLOWING_KEY, JSON.stringify([{ kind: 'term', value: 'gold', label: '"gold"', since: '2026-12-20T00:00:00Z' }]));
    window.dispatchEvent(new StorageEvent('storage', { key: FOLLOWING_KEY }));
  });
  expect(result.current.items.map((i) => i.value)).toEqual(['gold']);
});

it('is unavailable where the browser blocks storage', () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
  const { result } = renderHook(() => useWatchlist());
  expect(result.current.available).toBe(false);
  expect(result.current.follow({ kind: 'doc', value: 'x', label: 'x' })).toBe('blocked');
});
