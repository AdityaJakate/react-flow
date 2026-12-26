import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { countClick } from '../features/activity/activity';
import { ReaderPage } from './ReaderPage';

vi.mock('../features/activity/activity', () => ({ countClick: vi.fn() }));

beforeEach(() => {
  vi.mocked(countClick).mockClear();
  vi.spyOn(api, 'document').mockResolvedValue({
    document: { code: 'md-1', type: 'Master Direction', title: 'KYC Directions', issuedOn: '2025-11-28', applies: true, sourceUrl: 'https://www.rbi.org.in/x' },
    summary: ['One line'], todos: [], versions: [], links: [], obligations: [], penalties: [],
    chapters: [{ code: 'c1', name: 'Chapter I', paragraphs: [{ no: '1', text: 'Text' }] }],
  });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={['/documents/md-1']}>
        <Routes><Route path="/documents/:code" element={<ReaderPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
});

it('counts one open, the tab pressed, and the way to RBI', async () => {
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(vi.mocked(countClick).mock.calls).toEqual([['OPEN_DOCUMENT', 'md-1']]);

  fireEvent.click(screen.getByRole('tab', { name: /Summary/ }));
  expect(countClick).toHaveBeenLastCalledWith('OPEN_TAB', 'md-1', 'summary');

  fireEvent.click(screen.getByRole('link', { name: /Open on RBI's website/ }));
  expect(countClick).toHaveBeenLastCalledWith('OPEN_RBI', 'md-1');
  expect(countClick).toHaveBeenCalledTimes(3);
});
