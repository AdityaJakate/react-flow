import { screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { renderPage } from '../test/render';
import { HelpPage } from './HelpPage';

afterEach(() => vi.restoreAllMocks());

it('shows how much an editor has checked and where to look up old circulars', async () => {
  vi.spyOn(api, 'reviewCoverage').mockResolvedValue([{ entityType: 'NBFC', name: 'Non-banking financial company', liveDuties: 10, reviewed: 1, percent: 10 }]);
  renderPage(<HelpPage />, { path: '/help' });
  expect(await screen.findByRole('region', { name: 'How much an editor has checked' })).toBeInTheDocument();
  expect(await screen.findByText('1 (10%)')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Where did this circular go?' })).toHaveAttribute('href', '/crosswalk');
});

it('names the scope switch by its options', async () => {
  vi.spyOn(api, 'reviewCoverage').mockResolvedValue([]);
  renderPage(<HelpPage />, { path: '/help' });
  expect(await screen.findByText(/The switch at the top,/)).toHaveTextContent('The switch at the top, Applies to me or All, picks what applies to you or everything.');
});
