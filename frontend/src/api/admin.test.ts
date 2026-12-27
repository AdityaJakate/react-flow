import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { adminApi, queueParams } from './admin';

const calls = () => vi.mocked(fetch).mock.calls.map(([url, init]) => `${(init?.method ?? 'GET').toUpperCase()} ${String(url)}`);

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test';
  vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response('{}', { status: 200 }));
});
afterEach(() => vi.restoreAllMocks());

it('asks the server, not the browser, for duties with reports', () => {
  expect(queueParams({ state: 'reviewed', withReports: true, page: 2 })).toBe('state=reviewed&page=2&size=20&withReports=true');
  expect(queueParams({})).toBe('state=unchecked&page=0&size=20');
});

it('calls the new admin endpoints as the contract names them', async () => {
  await adminApi.reports({ status: 'all', page: 1 });
  await adminApi.reports({ status: 'new', size: 1 });
  await adminApi.activity(0);
  await adminApi.activity(30, 'none');
  await adminApi.activityByEntityType();
  await adminApi.dependencies('kyc A1');
  await adminApi.howItWorks();
  expect(calls()).toEqual([
    'GET /api/admin/reports?status=all&page=1&size=50',
    'GET /api/admin/reports?status=new&page=0&size=1',
    'GET /api/admin/activity?days=0',
    'GET /api/admin/activity?days=30&entityType=none',
    'GET /api/admin/activity/entity-types',
    'GET /api/admin/documents/kyc%20A1/dependencies',
    'GET /api/admin/how-it-works',
  ]);
});
