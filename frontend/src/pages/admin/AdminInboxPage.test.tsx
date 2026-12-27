import { screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { adminApi } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminInboxPage } from './AdminInboxPage';

beforeEach(() => {
  vi.spyOn(adminApi, 'rbiImportStatus').mockResolvedValue({ running: false, enabled: true, documents: {}, nextNotificationId: 1, lastRun: {} });
  vi.spyOn(adminApi, 'aiStatus').mockResolvedValue({ running: false, enabled: false, keySet: false, provider: 'claude', model: 'm', documents: {}, lastRun: {} });
  vi.spyOn(adminApi, 'inbox').mockResolvedValue([
    { id: 1, feed: 'Notifications', title: 'Amendment to KYC Directions', link: 'https://www.rbi.org.in/n1', publishedAt: '2026-12-22', status: 'NEW' },
    { id: 2, feed: 'Press releases', title: 'No link here', publishedAt: '2026-12-21', status: 'NEW' },
  ]);
});
afterEach(() => { vi.restoreAllMocks(); });

it("makes the inbox title the link to RBI's page, with no separate RBI button", async () => {
  renderPage(<AdminInboxPage />, { path: '/admin/inbox' });
  const link = await screen.findByRole('link', { name: /Amendment to KYC Directions/ });
  expect(link).toHaveAttribute('href', 'https://www.rbi.org.in/n1');
  expect(link).toHaveAttribute('target', '_blank');
  expect(screen.queryByRole('link', { name: 'RBI' })).not.toBeInTheDocument();
  const plain = screen.getByText('No link here').closest('tr')!;
  expect(within(plain).getAllByRole('link').map((l) => l.textContent)).toEqual(['Add']);
});
