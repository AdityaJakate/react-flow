import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import type { RbiReturn, ReturnsResult } from '../api/types';
import { renderPage, saveProfile } from '../test/render';
import { ReturnsPage } from './ReturnsPage';

const ret = (r: Partial<RbiReturn>): RbiReturn => ({
  id: 1, sno: '1', name: 'Return on important financial parameters', frequency: 'Monthly', filer: 'NBFCs with assets over ₹500 crore',
  mode: 'CIMS', entityTypes: ['NBFC'], sourceUrl: 'https://rbi.example/returns', readOn: '2026-12-26', duties: [], ...r,
});
const duty = (code: string, title = `Submit return ${code}`) => ({ code, title, documentCode: 'md-1', documentTitle: 'Returns Directions', para: '4' });
const result: ReturnsResult = {
  entityType: 'NBFC', total: 2, linkedDuties: 4, note: "RBI's list gives no due dates. Where an editor has read one from RBI's text, it shows here; otherwise check the paragraph.",
  sources: [{ url: 'https://rbi.example/returns', readOn: '2026-12-26', rows: 227 }],
  rows: [ret({ id: 1, code: 'DNBS10', duties: [duty('a'), duty('b'), duty('c'), duty('d')] }), ret({ id: 2, name: 'Statement of short-term dynamic liquidity', footnote: '@' })],
};

beforeEach(() => { vi.spyOn(api, 'returns').mockResolvedValue(result); });
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it('lists RBI returns for the entity type, with the no-due-dates note and where it was read', async () => {
  saveProfile({ entityType: 'NBFC' });
  renderPage(<ReturnsPage />, { path: '/returns' });
  expect(await screen.findByText(/RBI's list gives no due dates\. Where an editor has read one from RBI's text, it shows here; otherwise check the paragraph\./)).toBeInTheDocument();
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

const checked = (d: Partial<NonNullable<RbiReturn['due']>> = {}): NonNullable<RbiReturn['due']> => ({
  kind: 'recurring', frequency: 'quarterly', event: 'by the 15th of the month after each quarter',
  text: 'within 15 days from the end of each quarter', para: '12', documentCode: 'md-1', documentTitle: 'Returns Directions',
  words: 'Every quarter, by the 15th of the month after each quarter', nextDueOn: '2027-01-15', inCalendar: true,
  checkedBy: 'priya@example.com', checkedAt: '2026-12-24T10:00:00Z', ...d,
});

it('shows the editor-checked due date with its paragraph, and "Check the paragraph" where none is checked', async () => {
  vi.mocked(api.returns).mockResolvedValue({ ...result, checked: 1, rows: [ret({ id: 1, code: 'DNBS01', due: checked() }), ret({ id: 2, code: 'DNBS02' })] });
  renderPage(<ReturnsPage />, { path: '/returns' });
  const row = (await screen.findByText('DNBS01')).closest('tr')!;
  expect(within(row).getByText('Every quarter, by the 15th of the month after each quarter')).toBeInTheDocument();
  expect(within(row).getByRole('link', { name: 'Checked by an editor, para 12 of Returns Directions' })).toHaveAttribute('href', '/documents/md-1?tab=full#para-12');
  expect(within(screen.getByText('DNBS02').closest('tr')!).getByText('Check the paragraph')).toHaveClass('muted');
  expect(screen.getByText("Holds the 1 return with an editor-checked due date on a set day. The other 1 isn't in it.")).toBeInTheDocument();
});

it('downloads the returns calendar for the scope and says so', async () => {
  saveProfile({ entityType: 'NBFC' });
  vi.mocked(api.returns).mockResolvedValue({ ...result, rows: [ret({ id: 1, due: checked() })] });
  const download = vi.spyOn(api, 'download').mockResolvedValue({ blob: new Blob(['BEGIN:VCALENDAR']), filename: 'rbi-returns.ics' });
  Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() });
  const saved = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { names.push(this.download); });
  const names: string[] = [];
  renderPage(<ReturnsPage />, { path: '/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Calendar (.ics)' }));
  expect(download).toHaveBeenCalledWith(`/api/export/returns.ics?profile=${encodeURIComponent(JSON.stringify({ entityType: 'NBFC' }))}`);
  expect(await screen.findByText('Calendar downloaded')).toBeInTheDocument();
  expect(saved).toHaveBeenCalled();
  expect(names[0]).toMatch(/^rbi-simplify-returns-\d{4}-\d{2}-\d{2}\.ics$/);
});

it('turns the calendar off when no return has a checked date on a set day, and says why', async () => {
  vi.mocked(api.returns).mockResolvedValue({ ...result, rows: [ret({ id: 1, due: checked({ inCalendar: false }) })] });
  renderPage(<ReturnsPage />, { path: '/returns' });
  expect(await screen.findByRole('button', { name: 'Calendar (.ics)' })).toBeDisabled();
  expect(screen.getByText('No return has a checked due date that fits a calendar yet.')).toBeInTheDocument();
});

it('says why the calendar could not be made', async () => {
  vi.mocked(api.returns).mockResolvedValue({ ...result, rows: [ret({ id: 1, due: checked() })] });
  vi.spyOn(api, 'download').mockRejectedValue(new ApiError(429, 'slow down'));
  renderPage(<ReturnsPage />, { path: '/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Calendar (.ics)' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Too many downloads in a short time. Try again in a minute.');
});
