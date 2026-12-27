import { act, fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { CrosswalkResult } from '../api/types';
import { renderPage } from '../test/render';
import { CrosswalkPage } from './CrosswalkPage';

const sources: CrosswalkResult['sources'] = [
  { source: 'md_annex', sourceLabel: 'RBI text', rows: 0 },
  { source: 'withdrawn_list', sourceLabel: "RBI's list of withdrawn circulars", rows: 140, url: 'https://rbi.example/withdrawn', readOn: '2026-12-26' },
  { source: 'editor', sourceLabel: 'Our mapping', rows: 0 },
];
const found: CrosswalkResult = { q: 'fair practices', total: 2, limit: 50, sources, rows: [
  { id: 1, oldRefNo: 'DNBR.PD.CC.No.002', oldDate: '2015-07-01', oldTitle: 'Fair Practices Code', source: 'md_annex', sourceLabel: 'RBI text',
    to: { code: 'md-rbc', type: 'Master Direction', title: 'Responsible Business Conduct Directions', issuedOn: '2025-11-28', status: 'In force', statusKind: 'IN_FORCE', live: true },
    toPara: '3', onWithdrawnList: true },
  { id: 2, oldRefNo: 'DBOD.No.1', oldDate: '2010-01-01', oldTitle: 'Old notice', source: 'withdrawn_list', sourceLabel: "On RBI's list of withdrawn circulars",
    sourceUrl: 'https://rbi.example/withdrawn', onWithdrawnList: true },
] };

beforeEach(() => {
  vi.spyOn(api, 'crosswalk').mockImplementation(async (q: string) => (q ? { ...found, q } : { q: '', total: 0, limit: 50, rows: [], sources }));
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

it('says what it searches before anything is typed', async () => {
  renderPage(<CrosswalkPage />, { path: '/crosswalk' });
  expect(await screen.findByText("Search 140 old circulars from RBI's own lists, read on 26 Dec 2026.")).toBeInTheDocument();
  expect(screen.getByText(/RBI's list of withdrawn circulars: 140 rows loaded/)).toBeInTheDocument();
  expect(api.crosswalk).toHaveBeenCalledWith('');
});

it('searches after a pause, keeps the words in the address and lists where each circular went', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  renderPage(<CrosswalkPage />, { path: '/crosswalk' });
  fireEvent.change(screen.getByLabelText('Circular number or words from its title'), { target: { value: 'fair practices' } });
  expect(api.crosswalk).not.toHaveBeenCalledWith('fair practices');
  await act(async () => { vi.advanceTimersByTime(300); });
  expect(await screen.findByText('2 circulars found')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('/crosswalk?q=fair+practices');

  const [annex, listOnly] = screen.getAllByRole('listitem').filter((li) => li.classList.contains('crosswalk-row'));
  expect(within(annex).getByText('DNBR.PD.CC.No.002')).toBeInTheDocument();
  expect(within(annex).getByText('Issued 1 Jul 2015')).toBeInTheDocument();
  expect(within(annex).getByText('now in')).toHaveClass('sr-only');
  expect(within(annex).getByRole('link', { name: 'Responsible Business Conduct Directions' })).toHaveAttribute('href', '/documents/md-rbc');
  expect(within(annex).getByText('Para 3')).toBeInTheDocument();
  expect(within(annex).getByText('RBI text')).toBeInTheDocument();

  expect(within(listOnly).getByText("On RBI's list of withdrawn circulars")).toBeInTheDocument();
  expect(within(listOnly).getByText("RBI lists it as withdrawn but doesn't say where its rules went.")).toBeInTheDocument();
  expect(within(listOnly).getByRole('link', { name: /See RBI's list/ })).toHaveAttribute('href', 'https://rbi.example/withdrawn');
});

it('says when nothing matches', async () => {
  vi.mocked(api.crosswalk).mockImplementation(async (q: string) => ({ q, total: 0, limit: 50, rows: [], sources }));
  renderPage(<CrosswalkPage />, { path: '/crosswalk?q=zzz' });
  expect(await screen.findByRole('heading', { name: 'No circular matches "zzz"' })).toBeInTheDocument();
  expect(screen.getByText('Try the number as printed on the circular, or fewer words.')).toBeInTheDocument();
});
