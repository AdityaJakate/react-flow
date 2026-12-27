import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { adminApi } from '../../api/admin';
import { ApiError, api } from '../../api/client';
import type { RbiReturn, ReturnDue, ReturnsResult, View } from '../../api/types';
import { documentSummary } from '../../test/fixtures';
import { renderPage } from '../../test/render';
import { AdminReturnsPage } from './AdminReturnsPage';

const due = (d: Partial<ReturnDue> = {}): ReturnDue => ({
  kind: 'recurring', frequency: 'quarterly', text: 'within 15 days from the end of each quarter', para: '12', documentCode: 'md-1',
  documentTitle: 'Returns Directions', words: 'Every quarter, within 15 days of its end', inCalendar: true,
  checkedBy: 'priya@example.com', checkedAt: '2026-12-24T10:00:00Z', ...d,
});
const ret = (r: Partial<RbiReturn>): RbiReturn => ({ id: 1, sno: '1', name: 'Quarterly return', frequency: 'Quarterly', entityTypes: ['NBFC'],
  sourceUrl: 'https://rbi.example', readOn: '2026-12-26', duties: [{ code: 'o1', title: 'File it', documentCode: 'md-2', documentTitle: 'Other' }], ...r });
const list = (rows: RbiReturn[]): ReturnsResult => ({ total: rows.length, linkedDuties: 0, rows, sources: [], note: '' });
const view: View = { loaded: true, obligations: [], penalties: [], events: [],
  documents: [documentSummary({ code: 'md-1', title: 'Returns Directions' }), documentSummary({ code: 'md-2', title: 'Other Directions' })] };

beforeEach(() => {
  vi.spyOn(api, 'returns').mockResolvedValue(list([ret({ id: 1, code: 'DNBS01', due: due() }), ret({ id: 2, name: 'Monthly return', code: 'DNBS02' })]));
  vi.spyOn(api, 'view').mockResolvedValue(view);
});
afterEach(() => { vi.restoreAllMocks(); });

it('lists every return with its due date and who checked it, and counts those without one', async () => {
  renderPage(<AdminReturnsPage />, { path: '/admin/returns' });
  const checked = (await screen.findByText('DNBS01')).closest('tr')!;
  expect(within(checked).getByText('Every quarter, within 15 days of its end')).toBeInTheDocument();
  expect(within(checked).getByText('priya, 24 Dec 2026')).toBeInTheDocument();
  const unset = screen.getByText('DNBS02').closest('tr')!;
  expect(within(unset).getByText('Not set')).toHaveClass('badge-dashed');
  expect(within(unset).getByText('Not yet')).toBeInTheDocument();
  expect(screen.getByText('1 without a date')).toHaveAttribute('aria-live', 'polite');
  expect(api.returns).toHaveBeenCalledWith();
  fireEvent.click(screen.getByRole('switch', { name: 'Only returns without a date' }));
  expect(screen.queryByText('DNBS01')).not.toBeInTheDocument();
});

it('checks the fields first, then saves and says how the wording was read', async () => {
  vi.spyOn(adminApi, 'setReturnDue').mockResolvedValue(ret({ id: 2, due: due({ words: 'Every month, by the 7th', inCalendar: true }) }));
  renderPage(<AdminReturnsPage />, { path: '/admin/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Set due date: Monthly return' }));
  const panel = screen.getByRole('dialog', { name: 'Set due date: Monthly return' });
  expect(within(panel).getByLabelText('Document')).toHaveValue('md-2');
  fireEvent.click(within(panel).getByRole('button', { name: 'Save due date' }));
  expect(within(panel).getByLabelText(/Due wording from RBI's text/)).toHaveFocus();
  expect(within(panel).getByLabelText(/Due wording from RBI's text/)).toHaveAccessibleDescription(/Enter the due wording\./);
  expect(within(panel).getByLabelText('Paragraph')).toHaveAccessibleDescription(/Enter the paragraph number\./);
  expect(adminApi.setReturnDue).not.toHaveBeenCalled();

  fireEvent.change(within(panel).getByLabelText(/Due wording/), { target: { value: 'by the 7th of the following month' } });
  fireEvent.change(within(panel).getByLabelText('Paragraph'), { target: { value: '5.2' } });
  fireEvent.click(within(panel).getByRole('button', { name: 'Save due date' }));
  expect(await within(panel).findByRole('status')).toHaveTextContent('Saved. We read it as: Every month, by the 7th. In the calendar: yes.');
  expect(adminApi.setReturnDue).toHaveBeenCalledWith(2, { dueText: 'by the 7th of the following month', documentCode: 'md-2', para: '5.2' });
});

it("ties the server's refusal to the field it is about", async () => {
  vi.spyOn(adminApi, 'setReturnDue').mockRejectedValue(new ApiError(400, "Paragraph 99 is not in md-1's stored text."));
  renderPage(<AdminReturnsPage />, { path: '/admin/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Set due date: Quarterly return' }));
  const panel = screen.getByRole('dialog');
  fireEvent.click(within(panel).getByRole('button', { name: 'Save due date' }));
  await waitFor(() => expect(within(panel).getByLabelText('Paragraph')).toHaveFocus());
  expect(within(panel).getByLabelText('Paragraph')).toHaveAccessibleDescription(/That paragraph isn't stored for this document\. Check the number\./);
});

it('removes a checked due date', async () => {
  vi.spyOn(adminApi, 'clearReturnDue').mockResolvedValue(undefined);
  renderPage(<AdminReturnsPage />, { path: '/admin/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Set due date: Quarterly return' }));
  fireEvent.click(screen.getByRole('button', { name: 'Remove the due date' }));
  expect(await within(screen.getByRole('dialog')).findByRole('status')).toHaveTextContent('Removed. Readers see "Check the paragraph" again.');
  expect(adminApi.clearReturnDue).toHaveBeenCalledWith(1);
});

it('asks the editor to sign in again when the session has ended', async () => {
  vi.spyOn(adminApi, 'setReturnDue').mockRejectedValue(new ApiError(401, 'Sign in'));
  renderPage(<AdminReturnsPage />, { path: '/admin/returns' });
  fireEvent.click(await screen.findByRole('button', { name: 'Set due date: Quarterly return' }));
  fireEvent.click(screen.getByRole('button', { name: 'Save due date' }));
  expect(await screen.findByText('You were signed out. Sign in again to save.')).toBeInTheDocument();
});
