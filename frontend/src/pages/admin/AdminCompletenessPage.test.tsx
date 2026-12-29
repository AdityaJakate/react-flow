import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi } from '../../api/admin';
import { renderPage } from '../../test/render';
import { reviewItem } from '../../test/reviewFixtures';
import { AdminCompletenessPage } from './AdminCompletenessPage';

const lines = [
  reviewItem({ code: 'l1', title: 'Report frauds to RBI', address: 'Ch IV, 2(1)(b)', documentCode: 'frm' }),
  reviewItem({ code: 'l2', title: 'Keep records of fraud cases', sourceTag: 'AUTO_CHECKED', documentCode: 'frm' }),
  reviewItem({ code: 'l3', title: 'Name a senior officer', sourceTag: 'AUTO_CHECKED', address: 'Ch II, 1', documentCode: 'frm' }),
  reviewItem({ code: 'l4', title: 'RBI to examine the reports', bearer: 'rbi', documentCode: 'frm' }),
];
const checkedLines = [reviewItem({ code: 'r1', title: 'Board to review the fraud policy', reviewState: 'reviewed', documentCode: 'frm' })];
const sentences = {
  matched: 31, total: 40,
  items: [
    { id: 1, para: 'V/4', address: 'Ch V, 4(2)', sentence: 'The Audit Committee of the Board shall review the fraud cases every quarter.', disposition: 'open' as const },
    { id: 2, address: 'Ch VI, 2', sentence: 'The Reserve Bank shall examine the reports.', disposition: 'open' as const, bearer: 'rbi' as const },
  ],
};

beforeEach(() => {
  vi.spyOn(adminApi, 'document').mockResolvedValue({ code: 'frm', type: 'Master Direction', title: 'Fraud Risk Management Directions', issuedOn: '2024-07-15', summary: [], todos: [], published: true });
  // Document mode lists every live duty of the document, to check or checked, in one call.
  vi.spyOn(adminApi, 'reviewQueue').mockResolvedValue({ items: [...lines, ...checkedLines], page: 0, size: 100, total: 5,
    progress: { document: 'frm', total: 38, left: 26, done: 12, pendingSecondCheck: 0 } });
  vi.spyOn(adminApi, 'dutySentences').mockResolvedValue(sentences);
  vi.spyOn(adminApi, 'auditQueue').mockResolvedValue({ items: [{ id: 3, sampleKind: 'accepted', duty: reviewItem({ documentCode: 'frm' }) }], page: 0, size: 100, total: 1 });
  vi.spyOn(adminApi, 'batchAcceptable').mockResolvedValue({ enabled: true, eligible: ['l2', 'l3'], max: 10 });
  vi.spyOn(adminApi, 'aiRuns').mockResolvedValue([]);
});
afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });

const show = () => renderPage(<AdminCompletenessPage />, { path: '/admin/documents/frm/completeness', route: '/admin/documents/:code/completeness' });

it('says the extraction is incomplete, with the lines by label and the audit waiting', async () => {
  show();
  expect(await screen.findByText('Extraction incomplete: 31 of 40 duty sentences matched')).toBeInTheDocument();
  expect(screen.getByText('This document stays out of the weekly email until every flagged sentence has a duty or a reason.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Go to 1 possible missed duty' })).toHaveAttribute('href', '#missed');
  expect(adminApi.reviewQueue).toHaveBeenCalledWith({ document: 'frm', mode: 'document', size: 100 });
  expect(adminApi.reviewQueue).toHaveBeenCalledTimes(1);
  expect(await screen.findByText('Checked by an editor')).toBeInTheDocument();
  expect(screen.getByText('of 38 duties')).toBeInTheDocument();
  expect(screen.getByText('Passed automatic checks').nextSibling).toHaveTextContent('2');
  expect(screen.getByText('AI draft, not checked').nextSibling).toHaveTextContent('24');
  expect(await screen.findByText('1 waiting')).toBeInTheDocument();
});

it("lists the possible missed duties, with duty words in bold, and others' duties apart", async () => {
  show();
  const missed = await screen.findByRole('region', { name: 'Possible missed duties' });
  expect(within(missed).getByText('Ch V, 4(2)')).toBeInTheDocument();
  expect(within(missed).getByText('shall').tagName).toBe('STRONG');
  expect(within(missed).queryByText(/The Reserve Bank shall examine/)).not.toBeInTheDocument();
  const others = screen.getByRole('region', { name: "Not the entity's duty" });
  expect(within(others).getByText('The Reserve Bank shall examine the reports.')).toBeInTheDocument();
  expect(within(others).getByText('RBI to examine the reports')).toBeInTheDocument();
  expect(within(others).getAllByText('Who must do it: RBI')).toHaveLength(2);
});

it("lists a duty moved to another bearer while that change waits for a second check, labelled, as still in the register", async () => {
  const moved = reviewItem({ code: 'l5', title: 'Customer to give the bank the details', bearer: 'customer', documentCode: 'frm', reviewState: 'reviewed',
    sourceTag: 'SECOND_CHECK_PENDING', secondCheck: { state: 'pending', reason: 'edit', by: 'ravi' } });
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [...lines, ...checkedLines, moved], page: 0, size: 100, total: 6 });
  show();
  const others = await screen.findByRole('region', { name: "Not the entity's duty" });
  const row = (await within(others).findByRole('link', { name: 'Customer to give the bank the details' })).closest('li')!;
  expect(within(row).getByText('Who must do it: The customer')).toBeInTheDocument();
  expect(within(row).getByText('Edited, second check pending')).toBeInTheDocument();
  expect(within(row).getByText('Still in the register: the change of who must do it waits for a second editor.')).toBeInTheDocument();
  // A settled one says nothing of the kind.
  const rbi = within(others).getByRole('link', { name: 'RBI to examine the reports' }).closest('li')!;
  expect(rbi).not.toHaveTextContent('second check pending');
});

it('adds a missed sentence as a duty in one step, the server citing its paragraph and quoting it, then gives the keyboard back to the list', async () => {
  const add = vi.spyOn(adminApi, 'addDuty');
  const set = vi.spyOn(adminApi, 'setDisposition').mockResolvedValue({ ...sentences.items[0], disposition: 'added', obligationCode: 'ed-frm-1' });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Add as a duty' }));
  const must = screen.getByLabelText('Must do');
  expect(must).toHaveFocus();
  fireEvent.change(must, { target: { value: 'ACB to review fraud cases every quarter' } });
  fireEvent.click(screen.getByRole('button', { name: 'Add the duty' }));
  // Never the reader's address ("Ch V, 4(2)") as a citation, and never two calls that could leave a duty with an open sentence.
  await waitFor(() => expect(set).toHaveBeenCalledWith('frm', 1, { disposition: 'added', title: 'ACB to review fraud cases every quarter', dueText: undefined,
    dutyType: 'process' }));
  expect(add).not.toHaveBeenCalled();
  expect(await screen.findByText('Added as ed-frm-1.')).toBeInTheDocument();
  await waitFor(() => expect(screen.getByRole('region', { name: 'Possible missed duties' })).toHaveFocus());
});

it('marks a sentence covered by another duty, or no duty with a reason', async () => {
  const set = vi.spyOn(adminApi, 'setDisposition').mockResolvedValue({ ...sentences.items[0], disposition: 'covered' });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Covered by another duty' }));
  // Checked duties can cover a sentence too, not only the lines still to check.
  expect(await within(screen.getByLabelText('Covered by')).findByRole('option', { name: /^Board to review the fraud policy/ })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Mark as covered' }));
  expect(screen.getByLabelText('Covered by')).toHaveAccessibleDescription('Pick the duty that covers this sentence.');
  fireEvent.change(screen.getByLabelText('Covered by'), { target: { value: 'l1' } });
  fireEvent.click(screen.getByRole('button', { name: 'Mark as covered' }));
  await waitFor(() => expect(set).toHaveBeenCalledWith('frm', 1, { disposition: 'covered', obligationCode: 'l1' }));
  fireEvent.click(screen.getByRole('button', { name: 'No duty: give a reason' }));
  fireEvent.change(screen.getByLabelText('Why it sets no duty'), { target: { value: 'other' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save the reason' }));
  expect(screen.getByLabelText('Note (needed: say why)')).toHaveAccessibleDescription('Say why in the note: the reason is Other.');
  fireEvent.change(screen.getByLabelText('Note (needed: say why)'), { target: { value: 'A heading.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save the reason' }));
  await waitFor(() => expect(set).toHaveBeenLastCalledWith('frm', 1, { disposition: 'no_duty', reasonCode: 'other', note: 'A heading.' }));
});

it('accepts up to ten clean lines together, with the audit note', async () => {
  const accept = vi.spyOn(adminApi, 'batchAccept').mockResolvedValue({ batchId: 'b-1', accepted: ['l2'], sampledForAudit: 1, message: '1 line accepted. One in five goes to a blind audit.' });
  show();
  const card = (await screen.findByRole('heading', { name: 'Accept clean lines together' })).closest('section')!;
  expect(await within(card).findByText(/At most 10 at a time. 1 in 5 goes to a blind audit./)).toBeInTheDocument();
  expect(within(card).getByText('One audit error reopens the whole batch. Batch accept turns itself off if audit errors go above 3%.')).toBeInTheDocument();
  const button = await within(card).findByRole('button', { name: 'Accept 0 lines' });
  expect(button).toBeDisabled();
  fireEvent.click(within(card).getByRole('checkbox', { name: /Keep records of fraud cases/ }));
  fireEvent.click(within(card).getByRole('button', { name: 'Accept 1 line' }));
  await waitFor(() => expect(accept).toHaveBeenCalledWith('frm', ['l2']));
  expect(await screen.findByText('1 line accepted. One in five goes to a blind audit.')).toBeInTheDocument();
});

it('stops at the limit the server gives, and says so', async () => {
  const eligible = Array.from({ length: 11 }, (_, i) => `c${i}`);
  vi.mocked(adminApi.batchAcceptable).mockResolvedValue({ enabled: true, eligible, max: 10 });
  show();
  const card = (await screen.findByRole('heading', { name: 'Accept clean lines together' })).closest('section')!;
  const boxes = await within(card).findAllByRole('checkbox');
  boxes.slice(0, 10).forEach((b) => fireEvent.click(b));
  expect(within(card).getByText('(10 of at most 10 picked)')).toBeInTheDocument();
  expect(boxes[10]).toBeDisabled();
  expect(within(card).getByRole('button', { name: 'Accept 10 lines' })).toBeEnabled();
});

it('says why batch accept is off, and works on an older server', async () => {
  vi.mocked(adminApi.batchAcceptable).mockResolvedValue({ enabled: false, reason: 'Batch accept is off: 5.0% audit errors, over 3%.', eligible: [], max: 10 });
  vi.mocked(adminApi.dutySentences).mockRejectedValue(new ApiError(404, 'Not found'));
  show();
  expect(await screen.findByText('Batch accept is off: 5.0% audit errors, over 3%.')).toBeInTheDocument();
  expect((await screen.findAllByText("This server doesn't scan for missed duties yet.")).length).toBeGreaterThan(0);
});
