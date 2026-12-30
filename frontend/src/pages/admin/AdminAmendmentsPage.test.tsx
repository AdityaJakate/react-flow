import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi, type AmendmentsPage } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminAmendmentsPage } from './AdminAmendmentsPage';

const PAGE: AmendmentsPage = {
  items: [
    { id: 41, amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment', parentCode: 'md-13729', parentTitle: 'Fraud Directions', index: 1,
      kind: 'substitute_words', words: "In para 5.2, replace 'fifteen days' with 'seven days'.", status: 'failed',
      reason: "The words 'fifteen days' are not in para 5.2 as it stood on 1 Jun 2026.", effectiveOn: '2026-06-01',
      sentence: "In paragraph 5.2, for the words 'fifteen days', the words 'seven days' shall be substituted." },
    { id: 42, amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment', parentCode: 'md-13729', parentTitle: 'Fraud Directions', index: 2,
      operation: { kind: 'delete_part', target: '9' }, status: 'applied', appliedAt: '2026-06-01T02:45:00Z', effectiveOn: '2026-06-01' },
  ],
  counts: { applied: 1, failed: 1, pending: 0, manual: 0 },
};

afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });
const open = (path = '/admin/amendments') => renderPage(<AdminAmendmentsPage />, { path });

it('lists failed operations first, in plain words with the reason and RBI\'s sentence', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  open();
  const ops = await screen.findByRole('list', { name: 'Operations of Second amendment' });
  expect(adminApi.amendments).toHaveBeenCalledWith('failed');
  const [failed, applied] = within(ops).getAllByRole('listitem');
  expect(failed).toHaveTextContent("In para 5.2, replace 'fifteen days' with 'seven days'.");
  expect(failed).toHaveTextContent("The words 'fifteen days' are not in para 5.2 as it stood on 1 Jun 2026.");
  expect(failed).toHaveTextContent("RBI's words: In paragraph 5.2, for the words");
  expect(failed).toHaveTextContent('Failed');
  expect(applied).toHaveTextContent('Delete para 9.');
  expect(applied).toHaveTextContent('Applied');
  expect(within(applied).queryByRole('button', { name: 'Applied by hand' })).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Fraud Directions' })).toHaveAttribute('href', '/documents/md-13729');
  expect(screen.getByText(/takes effect 1 Jun 2026/)).toBeInTheDocument();
  expect(screen.getByRole('radio', { name: 'Failed (1)' })).toHaveAttribute('aria-checked', 'true');
});

it('switches the filter through the address', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  open();
  fireEvent.click(await screen.findByRole('radio', { name: 'All (2)' }));
  await waitFor(() => expect(adminApi.amendments).toHaveBeenLastCalledWith('all'));
  expect(screen.getByTestId('location')).toHaveTextContent('status=all');
});

it('retries an amendment and says what the server did', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  vi.spyOn(adminApi, 'applyAmendment').mockResolvedValue({ amendmentCode: 'nt-14010', applied: 2, message: '2 applied, 0 failed.' });
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Retry' }));
  await waitFor(() => expect(adminApi.applyAmendment).toHaveBeenCalledWith('nt-14010'));
  expect(await screen.findAllByText('2 applied, 0 failed.')).not.toHaveLength(0);
  expect(adminApi.amendments).toHaveBeenCalledTimes(2);
});

it('marks an operation as applied by hand only with a note', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  vi.spyOn(adminApi, 'markAmendmentManual').mockResolvedValue({ amendmentCode: 'nt-14010', manual: 1, message: '1 applied by hand.' });
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Applied by hand' }));
  const note = screen.getByLabelText('How you applied it (needed)');
  expect(note).toHaveFocus();
  fireEvent.click(screen.getByRole('button', { name: 'Save: applied by hand' }));
  expect(await screen.findByText('Say how you applied it, so the next editor knows.')).toBeInTheDocument();
  expect(adminApi.markAmendmentManual).not.toHaveBeenCalled();
  fireEvent.change(note, { target: { value: "RBI's consolidated text already reads seven days." } });
  fireEvent.click(screen.getByRole('button', { name: 'Save: applied by hand' }));
  await waitFor(() => expect(adminApi.markAmendmentManual).toHaveBeenCalledWith('nt-14010', "RBI's consolidated text already reads seven days.", [41]));
});

it('gives the keyboard back to the button on Cancel', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Applied by hand' }));
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Applied by hand' })).toHaveFocus());
});

it('shows the server\'s words for a refused change', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue(PAGE);
  vi.spyOn(adminApi, 'applyAmendment').mockRejectedValue(new ApiError(400, 'This document is not an amendment.'));
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Retry' }));
  expect(await screen.findByText('This document is not an amendment.')).toBeInTheDocument();
});

it('says so on an older server, and when nothing failed', async () => {
  vi.spyOn(adminApi, 'amendments').mockRejectedValue(new ApiError(404, 'Not found'));
  const { unmount } = open();
  expect(await screen.findByText("This server doesn't apply amendments yet")).toBeInTheDocument();
  unmount();
  vi.mocked(adminApi.amendments).mockResolvedValue({ items: [], counts: { applied: 3, failed: 0, pending: 0, manual: 0 } });
  open();
  expect(await screen.findByText('No failed operations')).toBeInTheDocument();
});

it('gives the keyboard to the list when a fixed operation leaves it, and to its row when it stays', async () => {
  let page = PAGE;
  vi.spyOn(adminApi, 'amendments').mockImplementation(async () => page);
  vi.spyOn(adminApi, 'markAmendmentManual').mockImplementation(async () => {
    page = { items: [], counts: { applied: 1, failed: 0, pending: 0, manual: 1 } };
    return { amendmentCode: 'nt-14010', manual: 1, message: '1 applied by hand.' };
  });
  const { unmount } = open();
  fireEvent.click(await screen.findByRole('button', { name: 'Applied by hand' }));
  fireEvent.change(screen.getByLabelText('How you applied it (needed)'), { target: { value: 'Done by hand.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save: applied by hand' }));
  expect(await screen.findByText('No failed operations')).toBeInTheDocument();
  await waitFor(() => expect(screen.getByLabelText('Operations')).toHaveFocus());
  unmount();

  page = PAGE;
  vi.mocked(adminApi.markAmendmentManual).mockImplementation(async () => {
    page = { ...PAGE, items: [{ ...PAGE.items[0], status: 'manual', note: 'Done by hand.' }, PAGE.items[1]] };
    return { amendmentCode: 'nt-14010', manual: 1, message: '1 applied by hand.' };
  });
  open('/admin/amendments?status=all');
  fireEvent.click(await screen.findByRole('button', { name: 'Applied by hand' }));
  fireEvent.change(screen.getByLabelText('How you applied it (needed)'), { target: { value: 'Done by hand.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save: applied by hand' }));
  const row = (await screen.findByText(/By hand\. Done by hand\./)).closest('li')!;
  await waitFor(() => expect(row).toHaveFocus());
});

it('says so when the amendment names no parent it could tell', async () => {
  vi.spyOn(adminApi, 'amendments').mockResolvedValue({ items: [{ ...PAGE.items[0], parentCode: undefined, parentTitle: undefined,
    reason: "The amendment names two documents, so we can't tell which it changes." }], counts: { failed: 1 } });
  open();
  expect(await screen.findByText(/The document it changes isn't known/)).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /undefined/ })).not.toBeInTheDocument();
});
