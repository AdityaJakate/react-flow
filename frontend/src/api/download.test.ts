import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, download, filenameOf } from './client';

afterEach(() => vi.restoreAllMocks());

it('reads the file name from Content-Disposition', () => {
  expect(filenameOf('attachment; filename="rbi-simplify-register-2026-12-26.csv"')).toBe('rbi-simplify-register-2026-12-26.csv');
  expect(filenameOf("attachment; filename*=UTF-8''dates%202026.ics")).toBe('dates 2026.ics');
  expect(filenameOf(null)).toBeUndefined();
});

it('returns the body as a blob with the server\'s name', async () => {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('a,b', { headers: { 'Content-Disposition': 'attachment; filename="r.csv"' } }));
  const file = await download('/api/export/register.csv');
  expect(file.filename).toBe('r.csv');
  expect(await file.blob.text()).toBe('a,b');
});

it('throws an ApiError with the status, so a 429 can be told apart', async () => {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('', { status: 429 }));
  await expect(download('/x')).rejects.toMatchObject({ status: 429 });
  vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('offline'));
  await expect(download('/x')).rejects.toBeInstanceOf(ApiError);
});
