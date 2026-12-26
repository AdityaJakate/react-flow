import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, SERVER_STARTING, request } from './client';

const NGINX_502 = '<html>\r\n<head><title>502 Bad Gateway</title></head>\r\n<body></body>\r\n</html>';
const reply = (body: string, status: number) => new Response(body, { status });

afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

describe('request', () => {
  it('shows a clear message instead of a JSON error when a proxy sends an HTML error page', async () => {
    vi.useFakeTimers();
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => reply(NGINX_502, 502));
    let err: unknown;
    const p = request('/api/meta').catch((e: unknown) => { err = e; });
    await vi.runAllTimersAsync();
    await p;
    expect(err).toBeInstanceOf(ApiError);
    if (!(err instanceof ApiError)) return;
    expect(err.message).toBe(SERVER_STARTING);
    expect(fetch).toHaveBeenCalledTimes(4);
  });

  it('retries a GET while the server starts, then returns the data', async () => {
    vi.useFakeTimers();
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(reply(NGINX_502, 502))
      .mockResolvedValueOnce(reply('{"ok":true}', 200));
    const p = request<{ ok: boolean }>('/api/meta');
    await vi.runAllTimersAsync();
    await expect(p).resolves.toEqual({ ok: true });
  });

  it('keeps the server error message for other failures', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(reply('{"error":"Not found"}', 404));
    await expect(request('/api/documents/x')).rejects.toThrow('Not found');
  });

  it('reads the message of a reply that names the problem in "message"', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(reply('{"message":"It\'s already running."}', 409));
    await expect(request('/api/admin/jobs/rss-ingest/run', { method: 'POST' })).rejects.toThrow("It's already running.");
  });
});
