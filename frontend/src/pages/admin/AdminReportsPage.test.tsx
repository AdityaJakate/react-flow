import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi, type ReportView, type ReportsPage } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminReportsPage } from './AdminReportsPage';

const report = (r: Partial<ReportView> = {}): ReportView => ({
  id: 7, obligationCode: 'ob-1', obligationTitle: 'Keep KYC records for five years', documentCode: 'kyc', documentTitle: 'KYC Master Direction',
  reviewed: false, message: 'The due date says 10 days but RBI says 14.', contact: 'a@x.in', createdAt: new Date(Date.now() - 2 * 3600_000).toISOString(),
  status: 'new', ...r,
});
const page = (items: ReportView[], counts = { new: 3, done: 12 }): ReportsPage => ({ items, page: 0, size: 50, total: items.length, counts });

const first = report();
const saved = (status: ReportView['status']): ReportView => ({ id: 7, obligationCode: 'ob-1', message: first.message, createdAt: first.createdAt, status });
const second = report({ id: 8, obligationCode: 'ob-2', obligationTitle: 'Report frauds', reviewed: true, contact: null, message: 'x'.repeat(200) });

beforeEach(() => { vi.spyOn(adminApi, 'reports').mockResolvedValue(page([first, second])); });
afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });

it('lists new reports with the duty, its document, the message, who sent it and when', async () => {
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  const table = await screen.findByRole('table', { name: 'Reports from readers' });
  expect(adminApi.reports).toHaveBeenLastCalledWith({ status: 'new', page: 0, size: 50 });
  expect(screen.getByText('3 new reports')).toBeInTheDocument();
  expect(screen.getByRole('radio', { name: 'New (3)' })).toHaveAttribute('aria-checked', 'true');
  expect(screen.getByRole('radio', { name: 'All (15)' })).toBeInTheDocument();
  const row = within(table).getByRole('link', { name: 'Keep KYC records for five years' }).closest('tr')!;
  expect(within(row).getByRole('link', { name: 'Keep KYC records for five years' })).toHaveAttribute('href', '/admin/review?ob=ob-1');
  expect(row).toHaveTextContent('KYC Master Direction');
  expect(row).toHaveTextContent('a@x.in');
  expect(row).toHaveTextContent('2 hours ago');
  const other = within(table).getByRole('link', { name: 'Report frauds' }).closest('tr')!;
  expect(within(other).getByRole('link', { name: 'Report frauds' })).toHaveAttribute('href', '/admin/review?ob=ob-2&state=reviewed');
  expect(other).toHaveTextContent('Not given');
  expect(within(other).getByText('Read all')).toBeInTheDocument();
  expect(within(row).queryByText('Read all')).not.toBeInTheDocument();
});

it('marks a report done, says so and moves the keyboard to the next row', async () => {
  const set = vi.spyOn(adminApi, 'setReportStatus').mockResolvedValue(saved('done'));
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: 'Mark done: Keep KYC records for five years' }));
  expect(await screen.findByText('Report marked done.')).toBeInTheDocument();
  expect(set).toHaveBeenCalledWith(7, 'done');
  await waitFor(() => expect(screen.getByRole('button', { name: 'Mark done: Report frauds' })).toHaveFocus());
});

it('reopens a done report', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([report({ status: 'done' })]));
  const set = vi.spyOn(adminApi, 'setReportStatus').mockResolvedValue(saved('new'));
  renderPage(<AdminReportsPage />, { path: '/admin/reports?status=done' });
  expect(await screen.findByText('12 done reports')).toBeInTheDocument();
  fireEvent.click(await screen.findByRole('button', { name: 'Reopen: Keep KYC records for five years' }));
  expect(await screen.findByText("Report reopened. It's under New again.")).toBeInTheDocument();
  expect(set).toHaveBeenCalledWith(7, 'new');
});

it("says so when a report can't be updated", async () => {
  vi.spyOn(adminApi, 'setReportStatus').mockRejectedValue(new ApiError(500, 'Boom'));
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: 'Mark done: Keep KYC records for five years' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't update the report. Try again.");
});

it('switches to all reports, with their status, and back to the first page', async () => {
  renderPage(<AdminReportsPage />, { path: '/admin/reports?page=2' });
  fireEvent.click(await screen.findByRole('radio', { name: 'All (15)' }));
  await waitFor(() => expect(adminApi.reports).toHaveBeenLastCalledWith({ status: 'all', page: 0, size: 50 }));
  expect(screen.getByTestId('location')).toHaveTextContent('/admin/reports?status=all');
  expect(await screen.findByText('15 reports')).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Status' })).toBeInTheDocument();
});

it('says when a duty is gone', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([report({ obligationTitle: null, documentTitle: null })]));
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  expect(await screen.findByText('Duty no longer exists')).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /Open in review/ })).not.toBeInTheDocument();
});

it.each([
  ['', 'No new reports.'],
  ['?status=done', 'No reports are done yet.'],
  ['?status=all', 'No reader has reported an error yet.'],
])('says what an empty view means (%s)', async (query, text) => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([], { new: 0, done: 0 }));
  renderPage(<AdminReportsPage />, { path: `/admin/reports${query}` });
  expect(await screen.findByText(text)).toBeInTheDocument();
});

it('keeps the keyboard on the same row in All, where it stays with its new status', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([first, second]));
  vi.spyOn(adminApi, 'setReportStatus').mockImplementation(async () => {
    // The row is now done: the list read after the change shows Reopen on it.
    vi.mocked(adminApi.reports).mockResolvedValue(page([{ ...first, status: 'done' }, second]));
    return saved('done');
  });
  renderPage(<AdminReportsPage />, { path: '/admin/reports?status=all' });
  fireEvent.click(await screen.findByRole('button', { name: 'Mark done: Keep KYC records for five years' }));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Reopen: Keep KYC records for five years' })).toHaveFocus());
});

it('goes back to the last page that has rows when this page comes back empty', async () => {
  // Page 3 of 2: the last report there was marked done elsewhere.
  vi.mocked(adminApi.reports).mockImplementation(async ({ page: p = 0 }) =>
    (p === 2 ? { ...page([], { new: 60, done: 0 }), page: 2, total: 60 } : { ...page([first], { new: 60, done: 0 }), page: p, total: 60 }));
  renderPage(<AdminReportsPage />, { path: '/admin/reports?page=2' });
  await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/admin/reports?page=1'));
  expect(adminApi.reports).toHaveBeenLastCalledWith({ status: 'new', page: 1, size: 50 });
  expect(await screen.findByRole('link', { name: 'Keep KYC records for five years' })).toBeInTheDocument();
});

it('goes back to the first page when nothing is left', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue({ ...page([], { new: 0, done: 0 }), total: 0 });
  renderPage(<AdminReportsPage />, { path: '/admin/reports?page=1' });
  await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/admin\/reports$/));
  expect(await screen.findByText('No new reports.')).toBeInTheDocument();
});

const typed = report({ id: 9, contact: undefined, type: 'date_or_deadline', typeLabel: 'A date or deadline is wrong', status: 'received', statusLabel: 'Received',
  hasContact: true, contactMasked: 'a***@gmail.com' });

it('shows what the reader picked, the status and the masked contact, with Reveal that is logged', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([typed], { new: 1, done: 0, received: 1, beingChecked: 0, fixed: 0, noChange: 0 } as never));
  const reveal = vi.spyOn(adminApi, 'revealContact').mockResolvedValue({ contact: 'asha@gmail.com', deleteAfter: null });
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  const table = await screen.findByRole('table', { name: 'Reports from readers' });
  expect(within(table).getByRole('columnheader', { name: 'What looks wrong' })).toBeInTheDocument();
  expect(within(table).getByRole('columnheader', { name: 'Status' })).toBeInTheDocument();
  const row = within(table).getByText('A date or deadline is wrong').closest('tr')!;
  expect(row).toHaveTextContent('Received');
  expect(row).toHaveTextContent('a***@gmail.com');
  expect(row).not.toHaveTextContent('asha@gmail.com');
  const button = within(row).getByRole('button', { name: 'Reveal' });
  expect(button).toHaveAccessibleDescription(/Each reveal is logged/);
  fireEvent.click(button);
  await waitFor(() => expect(reveal).toHaveBeenCalledWith(9));
  expect(await within(row).findByText('asha@gmail.com')).toBeInTheDocument();
  expect(within(row).queryByRole('button', { name: 'Reveal' })).not.toBeInTheDocument();
  expect(screen.getByTestId('live-region')).toHaveTextContent('Contact shown. Revealing it was logged.');
});

it("sets a report's status with a note the reader sees", async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([typed]));
  const set = vi.spyOn(adminApi, 'setReportStatus').mockResolvedValue({ ...typed, status: 'fixed' });
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: 'Change status: Keep KYC records for five years' }));
  const status = screen.getByLabelText('Status');
  expect(status).toHaveFocus();
  fireEvent.change(status, { target: { value: 'fixed' } });
  const note = screen.getByLabelText('Note for the reader (optional)');
  expect(note).toHaveAccessibleDescription(/Shown on the reader's tracking page/);
  fireEvent.change(note, { target: { value: 'The due date now says 14 days.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save status' }));
  await waitFor(() => expect(set).toHaveBeenCalledWith(9, 'fixed', 'The due date now says 14 days.'));
  expect(await screen.findByText('Status set: Fixed.')).toBeInTheDocument();
});

it('keeps the status form and its note when saving fails, and the keyboard on a row that stays under New', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([typed, report({ id: 10, obligationTitle: 'Another duty' })]));
  const set = vi.spyOn(adminApi, 'setReportStatus').mockRejectedValueOnce(new ApiError(500, 'Oops')).mockResolvedValue({ ...typed, status: 'being_checked' });
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: 'Change status: Keep KYC records for five years' }));
  fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'being_checked' } });
  fireEvent.change(screen.getByLabelText('Note for the reader (optional)'), { target: { value: 'Reading the paragraph.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save status' }));
  expect(await screen.findByText("Couldn't update the report. Try again.")).toBeInTheDocument();
  expect(screen.getByLabelText('Note for the reader (optional)')).toHaveValue('Reading the paragraph.');
  fireEvent.click(screen.getByRole('button', { name: 'Save status' }));
  await waitFor(() => expect(set).toHaveBeenCalledTimes(2));
  // Being checked is still open, so the row stays under New and keeps the keyboard.
  await waitFor(() => expect(screen.getByRole('button', { name: 'Change status: Keep KYC records for five years' })).toHaveFocus());
});

it('moves the keyboard to the contact a Reveal showed', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([typed]));
  vi.spyOn(adminApi, 'revealContact').mockResolvedValue({ contact: 'asha@gmail.com', deleteAfter: null });
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: 'Reveal' }));
  await waitFor(() => expect(screen.getByText('asha@gmail.com')).toHaveFocus());
});

it('keeps the note under 500 characters', async () => {
  vi.mocked(adminApi.reports).mockResolvedValue(page([typed]));
  const set = vi.spyOn(adminApi, 'setReportStatus');
  renderPage(<AdminReportsPage />, { path: '/admin/reports' });
  fireEvent.click(await screen.findByRole('button', { name: /Change status/ }));
  fireEvent.change(screen.getByLabelText('Note for the reader (optional)'), { target: { value: 'x'.repeat(501) } });
  fireEvent.click(screen.getByRole('button', { name: 'Save status' }));
  expect(screen.getByLabelText('Note for the reader (optional)')).toHaveAccessibleDescription(/Keep the note under 500 characters\./);
  expect(set).not.toHaveBeenCalled();
});
