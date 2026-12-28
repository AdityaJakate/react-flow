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
const sentences = {
  matched: 31, total: 40,
  items: [
    { id: 1, address: 'Ch V, 4(2)', sentence: 'The Audit Committee of the Board shall review the fraud cases every quarter.', disposition: 'open' as const },
    { id: 2, address: 'Ch VI, 2', sentence: 'The Reserve Bank shall examine the reports.', disposition: 'open' as const, bearer: 'rbi' as const },
  ],
};

beforeEach(() => {
  vi.spyOn(adminApi, 'document').mockResolvedValue({ code: 'frm', type: 'Master Direction', title: 'Fraud Risk Management Directions', issuedOn: '2024-07-15', summary: [], todos: [], published: true });
  vi.spyOn(adminApi, 'reviewQueue').mockResolvedValue({ items: lines, page: 0, size: 100, total: 38, progress: { document: 'frm', total: 38, left: 26, done: 12, pendingSecondCheck: 0 } });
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

it('adds a missed sentence as a duty, with the sentence as its quote, then records it', async () => {
  const add = vi.spyOn(adminApi, 'addDuty').mockResolvedValue({ code: 'ed-frm-1', verdict: 'add', created: ['ed-frm-1'], retired: [] });
  const set = vi.spyOn(adminApi, 'setDisposition').mockResolvedValue({ ...sentences.items[0], disposition: 'added', obligationCode: 'ed-frm-1' });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Add as a duty' }));
  const must = screen.getByLabelText('Must do');
  expect(must).toHaveFocus();
  fireEvent.change(must, { target: { value: 'ACB to review fraud cases every quarter' } });
  fireEvent.click(screen.getByRole('button', { name: 'Add the duty' }));
  await waitFor(() => expect(add).toHaveBeenCalledWith('frm', { title: 'ACB to review fraud cases every quarter', para: 'Ch V, 4(2)',
    quote: sentences.items[0].sentence, dueText: undefined, dutyType: 'process' }));
  await waitFor(() => expect(set).toHaveBeenCalledWith('frm', 1, { disposition: 'added', obligationCode: 'ed-frm-1' }));
  expect(await screen.findByText('Added as ed-frm-1.')).toBeInTheDocument();
});

it('marks a sentence covered by another duty, or no duty with a reason', async () => {
  const set = vi.spyOn(adminApi, 'setDisposition').mockResolvedValue({ ...sentences.items[0], disposition: 'covered' });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Covered by another duty' }));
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

it('says why batch accept is off, and works on an older server', async () => {
  vi.mocked(adminApi.batchAcceptable).mockResolvedValue({ enabled: false, reason: 'Batch accept is off: 5.0% audit errors, over 3%.', eligible: [], max: 10 });
  vi.mocked(adminApi.dutySentences).mockRejectedValue(new ApiError(404, 'Not found'));
  show();
  expect(await screen.findByText('Batch accept is off: 5.0% audit errors, over 3%.')).toBeInTheDocument();
  expect((await screen.findAllByText("This server doesn't scan for missed duties yet.")).length).toBeGreaterThan(0);
});
