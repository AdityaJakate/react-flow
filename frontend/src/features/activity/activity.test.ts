import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { countClick } from './activity';

const flush = () => vi.waitFor(() => expect(fetch).toHaveBeenCalled());
const sent = () => vi.mocked(fetch).mock.calls.filter(([url]) => url === '/api/activity').map(([, init]) => JSON.parse(String(init!.body)));

beforeEach(() => {
  localStorage.clear();
  document.cookie = 'XSRF-TOKEN=test';
  vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(null, { status: 204 }));
});
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

it('marks the first open of the day only', async () => {
  countClick('OPEN_DOCUMENT', 'md-1'); countClick('OPEN_DOCUMENT', 'md-1'); countClick('OPEN_DOCUMENT', 'md-2');
  await vi.waitFor(() => expect(sent()).toHaveLength(3));
  expect(sent().map((b) => b.firstToday)).toEqual([true, false, true]);
});

it('starts again on a new day in India', async () => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime('2026-12-26T18:00:00Z'); countClick('OPEN_DOCUMENT', 'md-1'); // 23:30 on 26 Dec in India
  vi.setSystemTime('2026-12-26T19:00:00Z'); countClick('OPEN_DOCUMENT', 'md-1'); // 00:30 on 27 Dec in India
  await vi.waitFor(() => expect(sent()).toHaveLength(2));
  expect(sent().map((b) => b.firstToday)).toEqual([true, true]);
});

it('sends only the click', async () => {
  countClick('OPEN_TAB', 'md-1', 'summary');
  await flush();
  expect(sent()[0]).toEqual({ action: 'OPEN_TAB', documentCode: 'md-1', tab: 'summary', firstToday: false });
});

it('stays silent when the API fails', async () => {
  vi.mocked(fetch).mockRejectedValue(new Error('offline'));
  expect(() => countClick('OPEN_RBI', 'md-1')).not.toThrow();
  await flush();
});

it('counts the open but no new person when storage is blocked', async () => {
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
  expect(() => countClick('OPEN_DOCUMENT', 'md-1')).not.toThrow();
  await flush();
  expect(sent()[0].firstToday).toBe(false);
});

it("sends the entity type this browser picked, and nothing else about the visitor", async () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC', layer: 'Base Layer', activities: ['gold'] }));
  countClick('OPEN_RBI', 'md-1');
  await flush();
  expect(sent()[0]).toEqual({ action: 'OPEN_RBI', documentCode: 'md-1', firstToday: false, entityType: 'NBFC' });
});
