import { screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi } from '../../api/admin';
import { renderPage } from '../../test/render';
import { ReportsNavLink } from './ReportsNavLink';

const counts = (n: number) => ({ items: [], page: 0, size: 1, total: n, counts: { new: n, done: 4 } });
afterEach(() => vi.restoreAllMocks());

it('shows how many reports are new, read out in words', async () => {
  vi.spyOn(adminApi, 'reports').mockResolvedValue(counts(3));
  renderPage(<ReportsNavLink />);
  expect(await screen.findByRole('link', { name: 'Reports, 3 new' })).toHaveAttribute('href', '/admin/reports');
  expect(adminApi.reports).toHaveBeenCalledWith({ status: 'new', size: 1 });
});

it('shows 99+ above 99 but reads the real number', async () => {
  vi.spyOn(adminApi, 'reports').mockResolvedValue(counts(140));
  renderPage(<ReportsNavLink />);
  expect(await screen.findByText('99+')).toBeInTheDocument();
  expect(screen.getByRole('link')).toHaveAccessibleName('Reports, 140 new');
});

it('shows no badge when nothing is new', async () => {
  vi.spyOn(adminApi, 'reports').mockResolvedValue(counts(0));
  renderPage(<ReportsNavLink />);
  await vi.waitFor(() => expect(adminApi.reports).toHaveBeenCalled());
  expect(screen.getByRole('link', { name: 'Reports' })).toBeInTheDocument();
});
