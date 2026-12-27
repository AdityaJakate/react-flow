import { screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { documentSummary } from '../test/fixtures';
import { renderPage } from '../test/render';
import { DocumentsPage } from './DocumentsPage';

beforeEach(() => {
  vi.spyOn(api, 'view').mockResolvedValue({ loaded: true, obligations: [], penalties: [], events: [],
    documents: [documentSummary({ code: 'md-1', title: 'KYC Directions', sourceUrl: 'https://www.rbi.org.in/kyc' })] });
});
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it("makes the title the row's only link, with no separate RBI button", async () => {
  renderPage(<DocumentsPage />, { path: '/documents' });
  const row = (await screen.findByRole('link', { name: 'KYC Directions' })).closest('tr')!;
  expect(within(row).getAllByRole('link')).toHaveLength(1);
  expect(within(row).getByRole('link')).toHaveAttribute('href', '/documents/md-1');
  expect(screen.queryByRole('link', { name: 'RBI' })).not.toBeInTheDocument();
});
