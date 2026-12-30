import { screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminLayout } from './AdminLayout';

afterEach(() => vi.restoreAllMocks());

it('lists the editors\' tabs in order, Reports with its new count and How it works last', async () => {
  vi.spyOn(adminApi, 'me').mockResolvedValue({ signedIn: true, username: 'asha' });
  vi.spyOn(adminApi, 'reports').mockResolvedValue({ items: [], page: 0, size: 1, total: 3, counts: { new: 3, done: 0 } });
  renderPage(<AdminLayout />, { path: '/admin' });
  const nav = await screen.findByRole('navigation', { name: 'Editors' });
  const links = within(nav).getAllByRole('link');
  expect(links.map((l) => l.getAttribute('href'))).toEqual([
    '/admin', '/admin/review', '/admin/checks', '/admin/reports', '/admin/returns', '/admin/amendments', '/admin/successors', '/admin/inbox', '/admin/activity', '/admin/accuracy', '/admin/jobs', '/admin/how-it-works',
  ]);
  expect(await within(nav).findByRole('link', { name: 'Reports, 3 new' })).toBeInTheDocument();
});
