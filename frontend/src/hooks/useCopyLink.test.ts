import { act, renderHook } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { COPIED_FOR_MS, useCopyLink } from './useCopyLink';

afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); Object.assign(navigator, { clipboard: undefined }); });

it('copies the link, says so, and goes back to "Copy link" after a moment', async () => {
  vi.useFakeTimers();
  const writeText = vi.fn().mockResolvedValue(undefined);
  Object.assign(navigator, { clipboard: { writeText } });
  const { result } = renderHook(() => useCopyLink());
  await act(() => result.current.copy('11A', 'http://localhost/documents/md-1?tab=full#para-11A', 'paragraph 11A'));
  expect(writeText).toHaveBeenCalledWith('http://localhost/documents/md-1?tab=full#para-11A');
  expect(result.current.copied).toBe('11A');
  expect(result.current.message).toBe('Link copied to paragraph 11A');
  act(() => { vi.advanceTimersByTime(COPIED_FOR_MS); });
  expect(result.current.copied).toBeUndefined();
});

it('puts the link in the address bar when the clipboard is blocked', async () => {
  Object.assign(navigator, { clipboard: { writeText: vi.fn().mockRejectedValue(new Error('denied')) } });
  const replace = vi.spyOn(window.history, 'replaceState');
  const { result } = renderHook(() => useCopyLink());
  await act(() => result.current.copy('4', 'http://localhost/documents/md-1?tab=full#para-4', 'paragraph 4'));
  expect(replace).toHaveBeenCalledWith(window.history.state, '', '/documents/md-1?tab=full#para-4');
  expect(result.current.copied).toBeUndefined();
  expect(result.current.message).toBe("Couldn't copy. The link is now in the address bar.");
});
