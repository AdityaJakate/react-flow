import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { RbiReturn, ReturnsResult } from '../api/types';
import { renderPage, saveProfile } from '../test/render';
import { ReturnsPage } from './ReturnsPage';

const ret = (r: Partial<RbiReturn>): RbiReturn => ({
  id: 1, sno: '1', name: 'Return on important financial parameters', frequency: 'Monthly', filer: 'NBFCs with assets over ₹500 crore',
  mode: 'CIMS', entityTypes: ['NBFC'], sourceUrl: 'https://rbi.example/returns', readOn: '2026-12-26', duties: [], ...r,
});
const duty = (code: string, title = `Submit return ${code}`) => ({ code, title, documentCode: 'md-1', documentTitle: 'Returns Directions', para: '4' });
const result: ReturnsResult = {
  entityType: 'NBFC', total: 2, linkedDuties: 4, note: "RBI's list gives no due dates. Check the paragraph for when each is due.",
  sources: [{ url: 'https://rbi.example/returns', readOn: '2026-12-26', rows: 227 }],
  rows: [ret({ id: 1, code: 'DNBS10', duties: [duty('a'), duty('b'), duty('c'), duty('d')] }), ret({ id: 2, name: 'Statement of short-term dynamic liquidity', footnote: '@' })],
};

beforeEach(() => { vi.spyOn(api, 'returns').mockResolvedValue(result); });
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it('lists RBI returns for the entity type, with the no-due-dates note and where it was read', async () => {
  saveProfile({ entityType: 'NBFC' });
  renderPage(<ReturnsPage />, { path: '/returns' });
  expect(await screen.findByText(/RBI's list gives no due dates\. Check the paragraph for when each is due\./)).toBeInTheDocument();
  expect(screen.getByText('Returns RBI lists for NBFCs, with the duties here that name each one.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /RBI's List of Returns Submitted to RBI/ })).toHaveAttribute('href', 'https://rbi.example/returns');
  expect(screen.getByText(/read on 26 Dec 2026/)).toBeInTheDocument();
  expect(api.returns).toHaveBeenCalledWith({ entityType: 'NBFC' });
  expect(screen.getByRole('link', { name: 'Returns to RBI' })).toHaveAttribute('aria-current', 'page');
});

it('links two duties, counts the rest, and says when none were found', async () => {
  renderPage(<ReturnsPage />, { path: '/returns' });
  const first = (await screen.findByText('DNBS10')).closest('tr')!;
  expect(within(first).getByRole('link', { name: 'Submit return a' })).toHaveAttribute('href', '/documents/md-1?tab=obligations#ob-a');
  fireEvent.click(within(first).getByRole('button', { name: 'and 2 more' }));
  expect(within(first).getAllByRole('link')).toHaveLength(4);
  expect(within(first).getAllByRole('link')[2]).toHaveFocus();
  const second = screen.getByText('Statement of short-term dynamic liquidity').closest('tr')!;
  expect(within(second).getByText('None found here')).toBeInTheDocument();
  expect(within(second).getByText('RBI: Master Directions will be issued soon.')).toBeInTheDocument();
  expect(api.returns).toHaveBeenCalledWith(undefined);
});

it('says when nothing is loaded for the type', async () => {
  vi.mocked(api.returns).mockResolvedValue({ ...result, rows: [], total: 0 });
  renderPage(<ReturnsPage />, { path: '/returns' });
  expect(await screen.findByText('No returns loaded for this entity type yet.')).toBeInTheDocument();
});
