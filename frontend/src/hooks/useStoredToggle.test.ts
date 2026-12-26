import { act, renderHook } from '@testing-library/react';
import { afterEach, vi } from 'vitest';
import { useStoredToggle } from './useStoredToggle';

afterEach(() => { localStorage.clear(); vi.restoreAllMocks(); });

it('starts from the default and remembers the choice', () => {
  const first = renderHook(() => useStoredToggle('test.key', false));
  expect(first.result.current[0]).toBe(false);
  act(() => first.result.current[1](true));
  expect(first.result.current[0]).toBe(true);
  expect(localStorage.getItem('test.key')).toBe('true');

  const again = renderHook(() => useStoredToggle('test.key', false));
  expect(again.result.current[0]).toBe(true);
});

it('still works when the browser blocks storage', () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
  const { result } = renderHook(() => useStoredToggle('test.key', true));
  expect(result.current[0]).toBe(true);
  act(() => result.current[1](false));
  expect(result.current[0]).toBe(false);
});
