import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, CHANGES_LIMIT, SERVER_STARTING, api, request, returnsCalendarPath } from './client';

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

describe('api.changes', () => {
  it('asks the site-wide feed once, with the start of the period, a limit and the profile when there is one', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => reply('[]', 200));
    await api.changes('2026-12-15T09:00:00.000Z', { entityType: 'NBFC' });
    await api.changes('2026-12-15T09:00:00.000Z');
    const urls = vi.mocked(fetch).mock.calls.map((c) => String(c[0]));
    expect(urls[0]).toBe(`/api/changes?since=2026-12-15T09%3A00%3A00.000Z&limit=${CHANGES_LIMIT}&profile=${encodeURIComponent('{"entityType":"NBFC"}')}`);
    expect(urls[1]).toBe(`/api/changes?since=2026-12-15T09%3A00%3A00.000Z&limit=${CHANGES_LIMIT}`);
  });
});

describe('the new reads', () => {
  const asked = () => vi.mocked(fetch).mock.calls.map((c) => String(c[0]));
  const ok = () => vi.spyOn(globalThis, 'fetch').mockImplementation(async () => reply('{}', 200));
  const profile = { entityType: 'NBFC' };
  const enc = encodeURIComponent(JSON.stringify(profile));

  it('asks for a document as on a date, with or without the profile', async () => {
    ok();
    await api.document('rbc', undefined, '2026-03-31');
    await api.document('rbc', profile, '2026-03-31');
    await api.document('rbc', profile);
    expect(asked()).toEqual(['/api/documents/rbc?asOn=2026-03-31', `/api/documents/rbc?profile=${enc}&asOn=2026-03-31`, `/api/documents/rbc?profile=${enc}`]);
  });

  it('asks for penalties with only the filters set, and searches FAQs', async () => {
    ok();
    await api.penalties();
    await api.penalties({ entityGroup: 'NBFC', theme: 'doc:md 1' });
    await api.faqs('know your customer');
    expect(asked()).toEqual(['/api/penalties', '/api/penalties?entityGroup=NBFC&theme=doc%3Amd%201', '/api/faqs?q=know%20your%20customer&limit=20']);
  });

  it('builds the returns calendar address for a profile or for everyone', () => {
    expect(returnsCalendarPath()).toBe('/api/export/returns.ics');
    expect(returnsCalendarPath(profile)).toBe(`/api/export/returns.ics?profile=${enc}`);
  });
});
