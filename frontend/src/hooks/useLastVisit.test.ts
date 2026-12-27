import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { LAST_VISIT_KEY, SEEN_AFTER_MS, useLastVisit } from './useLastVisit';

beforeEach(() => { vi.useFakeTimers(); vi.setSystemTime(new Date('2026-12-26T10:00:00Z')); });
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); localStorage.clear(); });

it('is undefined on a first visit and saves the time after a few seconds', () => {
  const { result } = renderHook(() => useLastVisit());
  expect(result.current).toBeUndefined();
  expect(localStorage.getItem(LAST_VISIT_KEY)).toBeNull();
  act(() => { vi.advanceTimersByTime(SEEN_AFTER_MS); });
  expect(localStorage.getItem(LAST_VISIT_KEY)).toBe('2026-12-26T10:00:05.000Z');
  // Kept for the whole visit, so the list doesn't empty while it is being read.
  expect(result.current).toBeUndefined();
});

it('reads the stored time once and saves the new one on leaving', () => {
  localStorage.setItem(LAST_VISIT_KEY, '2026-12-15T08:00:00.000Z');
  const { result, unmount } = renderHook(() => useLastVisit());
  expect(result.current).toBe('2026-12-15T08:00:00.000Z');
  act(() => { vi.advanceTimersByTime(1000); });
  unmount();
  expect(localStorage.getItem(LAST_VISIT_KEY)).toBe('2026-12-26T10:00:01.000Z');
});

it('ignores a stored value that is not a time, and works when storage is blocked', () => {
  localStorage.setItem(LAST_VISIT_KEY, 'yesterday');
  expect(renderHook(() => useLastVisit()).result.current).toBeUndefined();
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
  const { result, unmount } = renderHook(() => useLastVisit());
  expect(result.current).toBeUndefined();
  expect(() => unmount()).not.toThrow();
});
