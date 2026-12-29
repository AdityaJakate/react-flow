import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError, api } from '../../api/client';
import { adminApi } from '../../api/admin';
import { renderPage } from '../../test/render';
import { reviewItem } from '../../test/reviewFixtures';
import { AdminReviewPage } from './AdminReviewPage';

const first = reviewItem({
  code: 'a', title: 'Report frauds', reportsTotal: 1, reportsNew: 1, storedQuote: 'shall report frauds', quoteVerified: true,
  paragraphs: [{ no: '12', chapter: 'Chapter III', text: 'Every NBFC shall report frauds within 14 days.' }], textStored: true,
});
const second = reviewItem({ code: 'b', title: 'Keep records', para: '9', documentSourceUrl: 'https://rbi.example/md-1' });
const items = [first, second];

beforeEach(() => {
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [
    { code: 'NBFC', name: 'Non-banking financial company', regulator: 'RBI', loaded: true, attributeSchema: { fields: [] } },
  ] });
  vi.spyOn(adminApi, 'documents').mockResolvedValue([{ code: 'md-1', type: 'Master Direction', title: 'KYC Directions', issuedOn: '2025-11-28', published: true }]);
  vi.spyOn(adminApi, 'reviewQueue').mockResolvedValue({ items, page: 0, size: 20, total: 214 });
  vi.spyOn(adminApi, 'reviewItem').mockImplementation(async (code) => items.find((x) => x.code === code)!);
  vi.spyOn(adminApi, 'me').mockResolvedValue({ signedIn: true, username: 'asha' });
  vi.spyOn(adminApi, 'secondChecks').mockResolvedValue({ items: [], page: 0, size: 1, total: 6 });
  vi.spyOn(adminApi, 'reports').mockResolvedValue({ items: [], page: 0, size: 1, total: 3, counts: { new: 3, done: 0 } });
  vi.spyOn(adminApi, 'reviewReasons').mockRejectedValue(new ApiError(404, 'Not found'));
  vi.spyOn(adminApi, 'history').mockResolvedValue({ code: 'a', items: [] });
  vi.spyOn(adminApi, 'reportsFor').mockImplementation(async (code) => (code === 'a'
    ? [{ id: 7, obligationCode: 'a', message: 'Para 12 says 21 days.', contact: 'me@example.com', createdAt: '2026-12-24T05:00:00Z', status: 'new' }]
    : []));
});
afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });

const query = (patch: Record<string, unknown> = {}) =>
  ({ state: 'unchecked', entityType: undefined, document: undefined, withReports: false, page: 0, size: 20, ...patch });

it('lists the queue with its count and passes the filters to the API', async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  expect(await screen.findByText('214 to check')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Report frauds/ })).toBeInTheDocument();
  expect(adminApi.reviewQueue).toHaveBeenLastCalledWith(query());
  fireEvent.change(await screen.findByLabelText('Entity type'), { target: { value: 'NBFC' } });
  await waitFor(() => expect(adminApi.reviewQueue).toHaveBeenLastCalledWith(query({ entityType: 'NBFC' })));
  expect(screen.getByTestId('location')).toHaveTextContent('entityType=NBFC');
});

it('asks the server for duties with reports, and explains the switch', async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review?page=2' });
  const toggle = await screen.findByRole('switch', { name: 'Only duties with reports' });
  expect(toggle).toHaveAccessibleDescription('A duty has reports when a reader pressed Looks wrong on it. Open and closed reports both count.');
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [first], page: 0, size: 20, total: 12 });
  fireEvent.click(toggle);
  await waitFor(() => expect(adminApi.reviewQueue).toHaveBeenLastCalledWith(query({ withReports: true })));
  expect(await screen.findByText('12 to check with reports')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('reports=1');
  expect(screen.getByTestId('location')).not.toHaveTextContent('page=');
  expect(screen.getByRole('button', { name: /Report frauds/ })).toHaveTextContent('1 new report');
});

it('shows reviewed duties, newest review first, with who and when', async () => {
  const done = reviewItem({ code: 'r', title: 'Board approval', reviewState: 'reviewed', reviewedBy: 'asha', reviewedAt: '2026-12-12T10:00:00Z' });
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [done], page: 0, size: 20, total: 1032 });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a&page=1' });
  fireEvent.click(await screen.findByRole('radio', { name: 'Reviewed' }));
  await waitFor(() => expect(adminApi.reviewQueue).toHaveBeenLastCalledWith(query({ state: 'reviewed' })));
  expect(screen.getByTestId('location')).toHaveTextContent('/admin/review?state=reviewed');
  expect(await screen.findByText('1,032 reviewed')).toBeInTheDocument();
  expect(screen.getByText('Newest review first.')).toBeInTheDocument();
  const list = screen.getByRole('list', { name: 'Reviewed duties' });
  expect(within(list).getByRole('button', { name: /Board approval/ })).toHaveTextContent('Checked by asha · 12 Dec 2026');
});

it('takes a review back, opens the next duty and says so', async () => {
  const done = [
    reviewItem({ code: 'r', title: 'Board approval', reviewState: 'reviewed', reviewedBy: 'asha', reviewedAt: '2026-12-12T10:00:00Z' }),
    reviewItem({ code: 's', title: 'Fit and proper', reviewState: 'reviewed' }),
  ];
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: done, page: 0, size: 20, total: 2 });
  vi.mocked(adminApi.reviewItem).mockImplementation(async (code) => done.find((x) => x.code === code)!);
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'r', verdict: 'take_back', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?state=reviewed&ob=r' });
  expect(await screen.findByText('Checked by asha on 12 Dec 2026.')).toBeInTheDocument();
  fireEvent.click(await screen.findByRole('button', { name: 'Take review back' }));
  expect(await screen.findByText('Review taken back. The duty is under To check again.')).toBeInTheDocument();
  expect(verdict).toHaveBeenCalledWith('r', { verdict: 'take_back' });
  expect(screen.getByTestId('location')).toHaveTextContent('ob=s');
});

it("says so when a review can't be taken back", async () => {
  const done = reviewItem({ code: 'r', title: 'Board approval', reviewState: 'reviewed' });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(done);
  vi.spyOn(adminApi, 'verdict').mockRejectedValue(new ApiError(500, 'Boom'));
  renderPage(<AdminReviewPage />, { path: '/admin/review?state=reviewed&ob=r' });
  fireEvent.click(await screen.findByRole('button', { name: 'Take review back' }));
  expect(await screen.findByText("Couldn't save. Try again.")).toBeInTheDocument();
});

it('opens a duty by its code even when it is not on this page of the list', async () => {
  const elsewhere = reviewItem({ code: 'far', title: 'Report cyber incidents' });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(elsewhere);
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=far' });
  expect(await screen.findByRole('heading', { name: /Report cyber incidents far/ })).toBeInTheDocument();
  expect(adminApi.reviewItem).toHaveBeenCalledWith('far');
});

it("opens a duty with RBI's paragraph beside the AI's words, its heading focused", async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  fireEvent.click(await screen.findByRole('button', { name: /Report frauds/ }));
  const heading = await screen.findByRole('heading', { name: /Report frauds a/ });
  expect(heading).toHaveFocus();
  expect(screen.getByTestId('location')).toHaveTextContent('ob=a');
  expect(screen.getByRole('heading', { name: "RBI's text, para 12" })).toBeInTheDocument();
  const text = document.querySelector('.review-para .para-text')!;
  expect(text).toHaveTextContent('Every NBFC shall report frauds within 14 days.');
  // The stored quote is found in RBI's text and marked, and so are the meaning words.
  expect(text.querySelector('mark.quote-span')).toHaveTextContent('shall report frauds');
  expect(text.querySelector('mark.meaning-word')).toHaveTextContent('shall');
  expect(screen.getByText("Quote, matched to RBI's text")).toBeInTheDocument();
  expect(await screen.findByText('Para 12 says 21 days.')).toBeInTheDocument();
  expect(await screen.findByText(/From me@example.com · Sent 24 Dec 2026/)).toBeInTheDocument();
});

it("points to RBI's page when no text is stored", async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=b' });
  expect(await screen.findByRole('link', { name: /Read para 9 on RBI's page/ })).toHaveAttribute('href', 'https://rbi.example/md-1');
  expect(await screen.findByText('No reports for this duty.')).toBeInTheDocument();
});

it('accepts, opens the next duty and says so in the words the server sends', async () => {
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'accept', created: [], retired: [], message: 'Accepted and marked checked.' });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.click(await screen.findByRole('button', { name: 'Accept (A)' }));
  await waitFor(() => expect(screen.getByText('Accepted and marked checked.')).toBeInTheDocument());
  expect(screen.getByText('Next: Keep records')).toBeInTheDocument();
  expect(verdict).toHaveBeenCalledWith('a', { verdict: 'accept' });
  expect(screen.getByTestId('location')).toHaveTextContent('ob=b');
  expect(await screen.findByRole('heading', { name: /Keep records b/ })).toHaveFocus();
});

it('saves an edit of the duty type and who, with the reason it needs', async () => {
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'edit', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.change(await screen.findByLabelText('Duty type'), { target: { value: 'return' } });
  fireEvent.click(screen.getByRole('checkbox', { name: 'Chief Compliance Officer (CCO)' }));
  fireEvent.click(screen.getByRole('button', { name: 'Save edit (E)' }));
  const reason = screen.getByLabelText('Reason (needed for edit, split, merge or reject)');
  expect(reason).toHaveFocus();
  expect(reason).toHaveAccessibleDescription(/Pick a reason first/);
  expect(verdict).not.toHaveBeenCalled();
  fireEvent.change(reason, { target: { value: 'wording_unclear' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save edit (E)' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'edit', reasonCode: 'wording_unclear', changes: { dutyType: 'return', functions: ['cco'] } }));
  expect(await screen.findByText('Edit saved and locked.')).toBeInTheDocument();
});

it("ties the API's rule error to the Rule box, and can reset to the document's rule", async () => {
  vi.spyOn(adminApi, 'setApplicability').mockRejectedValue(new ApiError(400, 'Unknown attribute: colour.'));
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  const section = (await screen.findByRole('heading', { name: 'Who it covers' })).closest('section')!;
  expect(within(section).getByText('Who it covers: inherited from the document')).toBeInTheDocument();
  const box = within(section).getByLabelText('Rule');
  expect(box).toHaveValue('{\n  "attr": "entityType",\n  "in": [\n    "NBFC"\n  ]\n}');
  fireEvent.change(box, { target: { value: '{"attr":"colour","is":"blue"' } });
  fireEvent.click(within(section).getByRole('button', { name: 'Save who it covers' }));
  expect(box).toHaveAttribute('aria-invalid', 'true');
  expect(box).toHaveAccessibleDescription(/This isn't valid JSON/);
  fireEvent.change(box, { target: { value: '{"attr":"colour","is":"blue"}' } });
  fireEvent.click(within(section).getByRole('button', { name: 'Save who it covers' }));
  await waitFor(() => expect(box).toHaveAccessibleDescription(/Unknown attribute: colour\./));
  expect(box).toHaveFocus();
  fireEvent.click(within(section).getByRole('button', { name: "Use the document's rule" }));
  expect(box).toHaveValue('{\n  "attr": "entityType",\n  "in": [\n    "NBFC"\n  ]\n}');
  expect(box).not.toHaveAttribute('aria-invalid');
});

it('marks a report done', async () => {
  const done = vi.spyOn(adminApi, 'setReportStatus').mockResolvedValue({ id: 7, obligationCode: 'a', message: '', createdAt: '', status: 'done' });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.click(await screen.findByRole('button', { name: 'Mark done: Report frauds' }));
  await waitFor(() => expect(done).toHaveBeenCalledWith(7, 'done'));
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Report marked done'));
});

it('says when nothing is left with these filters', async () => {
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [], page: 0, size: 20, total: 0 });
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  expect(await screen.findByText('Nothing left to check with these filters.')).toBeInTheDocument();
});

it('accepts a duty opened from Reports that is not on this page: the detail closes, with no Next', async () => {
  const elsewhere = reviewItem({ code: 'far', title: 'Report cyber incidents' });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(elsewhere);
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'far', verdict: 'accept', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=far' });
  await screen.findByRole('heading', { name: /Report cyber incidents far/ });
  fireEvent.click(screen.getByRole('button', { name: 'Accept (A)' }));
  const toastText = await screen.findByText('Accepted.');
  expect(verdict).toHaveBeenCalledWith('far', { verdict: 'accept' });
  expect(toastText.closest('.Toastify__toast')).not.toHaveTextContent(/Next|Nothing left/);
  expect(screen.getByTestId('location')).not.toHaveTextContent('ob=');
  expect(screen.queryByRole('heading', { name: /Report frauds a/ })).not.toBeInTheDocument();
});

it('goes back to the last page with duties when this page comes back empty', async () => {
  vi.mocked(adminApi.reviewQueue).mockImplementation(async ({ page = 0 }) =>
    (page === 3 ? { items: [], page: 3, size: 20, total: 40 } : { items, page, size: 20, total: 40 }));
  renderPage(<AdminReviewPage />, { path: '/admin/review?page=3' });
  await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('page=1'));
  expect(await screen.findByRole('button', { name: /Report frauds/ })).toBeInTheDocument();
});

it('shows the automatic checks, the clause address and the exact quoted span', async () => {
  const text = 'Scope of the chapter. Every NBFC shall report frauds within 14 days. Provided that small ones may wait.';
  const start = text.indexOf('Every');
  const sentence = 'Every NBFC shall report frauds within 14 days.';
  // As the server sends it: the kind alone as sourceTag, the paragraphs labelled, the quoted one first.
  const checked = reviewItem({
    code: 'c', title: 'Report frauds', para: '2', address: 'Ch IV, 2(1)(b)', sourceTag: 'AUTO_CHECKED',
    storedQuote: sentence, quoteSentence: sentence, quoteStart: start, quoteEnd: start + sentence.length, quotePara: 'IV/2',
    quoteAnchor: 'paragraph', quoteVerified: true, textStored: true,
    paragraphs: [{ no: '2', chapter: 'Chapter IV', text, address: 'IV/2' }, { no: '2', chapter: 'Chapter I', text: 'Every bank shall keep a list.', address: 'I/2' }],
    checks: { sentenceFound: true, factsMatch: true, meaningKept: true, dueRead: true, problems: [] },
  });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(checked);
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=c' });
  expect(await screen.findByRole('heading', { name: /Report frauds c/ })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'KYC Directions' }).closest('p')).toHaveTextContent('KYC Directions · Ch IV, 2(1)(b)');
  expect(screen.getByText('Clause:').closest('p')).toHaveTextContent('Clause: Ch IV, 2(1)(b)');
  expect(screen.getByText('Passed automatic checks · not read by a person')).toHaveClass('badge-green');
  const chips = within(screen.getByRole('list', { name: 'Automatic checks' })).getAllByRole('listitem').map((li) => li.textContent);
  expect(chips).toEqual(['Exact sentence found', 'Numbers and dates match', 'Meaning words kept', 'Due rule read']);
  // The span is marked in Chapter IV's paragraph 2, not Chapter I's.
  const marks = document.querySelectorAll('mark.quote-span');
  expect(marks).toHaveLength(1);
  expect(marks[0]).toHaveTextContent(sentence);
  expect(marks[0].closest('.review-para')).toHaveTextContent('Chapter IV');
  expect(screen.getByText(/Highlighted: the exact sentence quoted/)).toBeInTheDocument();
});

it('names a failed check on its chip and lists the other problems', async () => {
  vi.mocked(adminApi.reviewItem).mockResolvedValue(reviewItem({
    code: 'f', title: 'Report frauds', sourceTag: 'AI_UNCHECKED',
    checks: { sentenceFound: true, factsMatch: false, meaningKept: false, dueRead: false,
      problems: ["Not in RBI's text: 21 days", 'Meaning flipped: shall became may', 'The due wording couldn\'t be read as a date or frequency: "soon"'] },
  }));
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=f' });
  const list = await screen.findByRole('list', { name: 'Automatic checks' });
  expect(within(list).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    'Exact sentence found', "Numbers and dates don't match: 21 days", 'Meaning flipped: shall became may', 'Due rule not read',
  ]);
  expect(within(list).getByText('Meaning flipped: shall became may')).toHaveClass('badge-amber');
  expect(screen.getByText('The due wording couldn\'t be read as a date or frequency: "soon"')).toBeInTheDocument();
  expect(screen.getAllByText('AI draft · not checked').length).toBeGreaterThan(0);
});

it("says the checks can't run when RBI's text isn't stored, and marks the sentence inside the stored quote", async () => {
  const storedQuote = 'Scope. Every NBFC shall keep records for five years. Records may be kept digitally.';
  const sentence = 'Every NBFC shall keep records for five years.';
  const start = storedQuote.indexOf(sentence);
  // As the server sends it: sentenceFound is null, so it is left out of the JSON.
  vi.mocked(adminApi.reviewItem).mockResolvedValue(reviewItem({
    code: 'n', title: 'Keep records', storedQuote, quoteSentence: sentence, quoteStart: start, quoteEnd: start + sentence.length,
    quotePara: '2', quoteAnchor: 'stored_quote', textStored: false, paragraphs: [],
    checks: { factsMatch: true, meaningKept: true, dueRead: true, problems: ["Can't check: RBI's text isn't stored."] },
  }));
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=n' });
  const list = await screen.findByRole('list', { name: 'Automatic checks' });
  expect(within(list).getByText("Can't check: RBI's text isn't stored")).toHaveClass('badge-neutral');
  expect(within(list).getByText("Can't check: RBI's text isn't stored").textContent).toBe("Can't check: RBI's text isn't stored (exact sentence)");
  const mark = document.querySelector('blockquote mark.quote-span');
  expect(mark).toHaveTextContent(sentence);
  expect(screen.getByText(/Highlighted: the sentence picked from this quote/)).toBeInTheDocument();
});

it('works one document at a time, in register order, with its progress and risk chips', async () => {
  const risky = reviewItem({ code: 'r1', title: 'Report a fraud to RBI within 14 days', address: 'Ch IV, 2(1)(b)',
    riskReasons: [{ code: 'dated_due', label: 'Has a date' }, { code: 'return', label: 'Return to RBI' }],
    checks: { sentenceFound: true, factsMatch: false, meaningKept: true, dueRead: true }, aiCheck: { verdict: 'partly', reason: 'Leaves out the proviso.' } });
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [risky], page: 0, size: 20, total: 31,
    progress: { document: 'md-1', total: 31, left: 9, done: 22, pendingSecondCheck: 3 } });
  renderPage(<AdminReviewPage />, { path: '/admin/review?document=md-1&state=reviewed' });
  expect(await screen.findByText('9 of 31 left')).toBeInTheDocument();
  // Document mode lists every live line, checked or not: no state is sent, and the To check / Reviewed tabs are gone.
  const { state: _none, ...noState } = query({ document: 'md-1', mode: 'document' });
  expect(adminApi.reviewQueue).toHaveBeenLastCalledWith(noState);
  expect(screen.queryByRole('radio', { name: 'To check' })).not.toBeInTheDocument();
  expect(screen.queryByRole('radio', { name: 'Reviewed' })).not.toBeInTheDocument();
  expect(screen.getByText('31 duties in this document')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: "This document's duties" })).toBeInTheDocument();
  const row = screen.getByRole('button', { name: /Report a fraud to RBI/ });
  expect(row).toHaveTextContent('KYC Directions · Ch IV, 2(1)(b)');
  for (const chip of ['Has a date', 'Return to RBI', '1 check failed', 'AI checker: partly supports']) expect(within(row).getByText(chip)).toBeInTheDocument();
  expect(screen.getByText(/J \/ K to move · A accept · E edit · R reject · S split · N add missed/)).toBeInTheDocument();
  expect(screen.getByText('Second check waiting: 6')).toBeInTheDocument();
  expect(screen.getByText('Reader reports: 3')).toBeInTheDocument();
});

it('moves with J and K and accepts with A, but not while typing in a field', async () => {
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'accept', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  await screen.findByRole('button', { name: /Report frauds/ });
  fireEvent.keyDown(document.body, { key: 'j' });
  await screen.findByRole('heading', { name: /Report frauds a/ });
  fireEvent.keyDown(document.body, { key: 'j' });
  expect(await screen.findByRole('heading', { name: /Keep records b/ })).toBeInTheDocument();
  fireEvent.keyDown(document.body, { key: 'k' });
  const heading = await screen.findByRole('heading', { name: /Report frauds a/ });
  fireEvent.keyDown(screen.getByLabelText('Must do'), { key: 'a' });
  expect(verdict).not.toHaveBeenCalled();
  fireEvent.keyDown(heading, { key: 'a' });
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'accept' }));
  expect(await screen.findByText('Accepted.')).toBeInTheDocument();
});

it('needs a reason to reject, sends the AI line fingerprint, and shows the second-check message', async () => {
  vi.mocked(adminApi.reviewItem).mockResolvedValue({ ...first, aiLineSha: 'sha-1', highRisk: true });
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'reject', created: [], retired: [], secondCheck: 'pending',
    message: 'Not retired yet: a second editor checks a high-risk reject.' });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  expect(await screen.findByText(/This is a high-risk line, so a second editor may need to check it/)).toBeInTheDocument();
  fireEvent.keyDown(document.body, { key: 'r' });
  expect(screen.getByLabelText('Reason (needed for edit, split, merge or reject)')).toHaveFocus();
  fireEvent.change(screen.getByLabelText('Reason (needed for edit, split, merge or reject)'), { target: { value: 'other' } });
  expect(screen.getByLabelText('Note (needed: say why)')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Reject (R)' }));
  expect(screen.getByLabelText('Note (needed: say why)')).toHaveFocus();
  fireEvent.change(screen.getByLabelText('Note (needed: say why)'), { target: { value: 'Explains, sets no duty.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Reject (R)' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'reject', reasonCode: 'other', note: 'Explains, sets no duty.', aiLineSha: 'sha-1' }));
  expect(await screen.findByText('Not retired yet: a second editor checks a high-risk reject.')).toBeInTheDocument();
});

it("warns before an edit that changes a number, and shows the server's refusal when the line changed", async () => {
  vi.spyOn(adminApi, 'verdict').mockRejectedValue(new ApiError(409, 'This duty changed since you opened it. Open it again before deciding.'));
  vi.mocked(adminApi.reviewItem).mockResolvedValue({ ...first, dueText: 'within 14 days' });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.change(await screen.findByLabelText('By when'), { target: { value: 'within 21 days' } });
  expect(screen.getByText(/Your edit changes a number or date, so a second editor checks it/)).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Reason (needed for edit, split, merge or reject)'), { target: { value: 'wrong_date_or_number' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save edit (E)' }));
  expect(await screen.findByText('This duty changed since you opened it. Open it again before deciding.')).toBeInTheDocument();
  expect(adminApi.verdict).toHaveBeenCalledWith('a', { verdict: 'edit', reasonCode: 'wrong_date_or_number', changes: { dueText: 'within 21 days' } });
});

it("won't accept a changed line without saving the edit", async () => {
  const verdict = vi.spyOn(adminApi, 'verdict');
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.change(await screen.findByLabelText('Must do'), { target: { value: 'Report frauds fast' } });
  fireEvent.click(screen.getByRole('button', { name: 'Accept (A)' }));
  expect(screen.getByRole('alert')).toHaveTextContent('You changed the line. Press Save edit to keep your changes, or undo them before you accept.');
  expect(verdict).not.toHaveBeenCalled();
});

it('splits a line into two duties with S', async () => {
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'split', created: ['ed-md-1-1', 'ed-md-1-2'], retired: ['a'] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  const heading = await screen.findByRole('heading', { name: /Report frauds a/ });
  fireEvent.keyDown(heading, { key: 's' });
  const form = screen.getByRole('form', { name: 'Split into separate duties' });
  const musts = within(form).getAllByLabelText('Must do');
  expect(musts[0]).toHaveFocus();
  fireEvent.click(within(form).getByRole('button', { name: 'Split' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('A split needs at least two duties');
  fireEvent.change(musts[1], { target: { value: 'Tell the Board of large frauds' } });
  fireEvent.change(screen.getByLabelText('Reason (needed for edit, split, merge or reject)'), { target: { value: 'two_duties_in_one' } });
  fireEvent.click(within(form).getByRole('button', { name: 'Split' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'split', reasonCode: 'two_duties_in_one', splitInto: [
    { title: 'Report frauds', plain: undefined, dueText: 'Undated: check para 12', para: '12' },
    { title: 'Tell the Board of large frauds', plain: undefined, dueText: undefined, para: '12' },
  ] }));
});

it("merges another duty of the same document into this one, from its lines to check and its checked lines", async () => {
  // Document mode lists every live line of the document in one call; a line waiting for a second check can't be merged.
  vi.mocked(adminApi.reviewQueue).mockImplementation(async (f) => (f.mode !== 'document' ? { items, page: 0, size: 20, total: 214 }
    : { items: [first, second, reviewItem({ code: 'c', title: 'Report frauds again' }),
        reviewItem({ code: 'd', title: 'Keep the fraud register', reviewState: 'reviewed' }),
        reviewItem({ code: 'e', title: 'Name the fraud officer', reviewState: 'reviewed', secondCheck: { state: 'pending', reason: 'edit', by: 'asha' } })],
      page: 0, size: 100, total: 5 }));
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'merge', created: [], retired: ['c'] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.click(await screen.findByRole('button', { name: 'Merge' }));
  const form = screen.getByRole('form', { name: 'Merge into this duty' });
  fireEvent.click(await within(form).findByRole('checkbox', { name: /Report frauds again/ }));
  expect(within(form).queryByRole('checkbox', { name: /^Report frauds .*· a$/ })).not.toBeInTheDocument();
  expect(within(form).getByRole('checkbox', { name: /Keep the fraud register/ })).toBeInTheDocument();
  expect(within(form).queryByRole('checkbox', { name: /Name the fraud officer/ })).not.toBeInTheDocument();
  expect(within(form).getAllByRole('checkbox')).toHaveLength(3);
  expect(adminApi.reviewQueue).toHaveBeenCalledWith({ mode: 'document', document: 'md-1', size: 100 });
  expect(adminApi.reviewQueue).not.toHaveBeenCalledWith(expect.objectContaining({ mode: 'document', state: 'reviewed' }));
  fireEvent.change(screen.getByLabelText('Reason (needed for edit, split, merge or reject)'), { target: { value: 'two_duties_in_one' } });
  fireEvent.click(within(form).getByRole('button', { name: 'Merge 1 into this one' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'merge', reasonCode: 'two_duties_in_one', mergeWith: ['c'] }));
});

it('says before saving that merging a high-risk duty waits for a second editor, and that a failed check brings it back', async () => {
  vi.mocked(adminApi.reviewQueue).mockImplementation(async (f) => (f.mode !== 'document' ? { items, page: 0, size: 20, total: 214 }
    : { items: [first, reviewItem({ code: 'c', title: 'Report frauds again' }), reviewItem({ code: 'h', title: 'File the fraud return', highRisk: true })],
      page: 0, size: 100, total: 3 }));
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.click(await screen.findByRole('button', { name: 'Merge' }));
  const form = screen.getByRole('form', { name: 'Merge into this duty' });
  fireEvent.click(await within(form).findByRole('checkbox', { name: /Report frauds again/ }));
  expect(screen.queryByText(/Merging a high-risk duty waits for a second editor/)).not.toBeInTheDocument();
  fireEvent.click(within(form).getByRole('checkbox', { name: /File the fraud return/ }));
  expect(screen.getByRole('note')).toHaveTextContent(
    'Merging a high-risk duty waits for a second editor. If that check fails, the merge is undone and the merged duties come back to check.');
  fireEvent.click(within(form).getByRole('checkbox', { name: /File the fraud return/ }));
  expect(screen.queryByText(/Merging a high-risk duty waits for a second editor/)).not.toBeInTheDocument();
});

it('in document mode, goes on after a verdict to the next line still to check, skipping checked ones', async () => {
  const lines = [
    reviewItem({ code: 'l1', title: 'Report frauds' }),
    reviewItem({ code: 'l2', title: 'Board approval', reviewState: 'reviewed', reviewedBy: 'ravi', reviewedAt: '2026-12-12T10:00:00Z' }),
    reviewItem({ code: 'l3', title: 'Name an officer', reviewState: 'reviewed', secondCheck: { state: 'pending', reason: 'edit', by: 'ravi' } }),
    reviewItem({ code: 'l4', title: 'Keep the register' }),
  ];
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: lines, page: 0, size: 20, total: 4,
    progress: { document: 'md-1', total: 4, left: 2, done: 2, pendingSecondCheck: 1 } });
  vi.mocked(adminApi.reviewItem).mockImplementation(async (code) => lines.find((x) => x.code === code)!);
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'l1', verdict: 'accept', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?document=md-1&ob=l1' });
  const list = await screen.findByRole('list', { name: "This document's duties" });
  // Checked lines say who checked them; a line waiting for a second check says so instead.
  expect(within(list).getByRole('button', { name: /Board approval/ })).toHaveTextContent('Checked by ravi · 12 Dec 2026');
  expect(within(list).getByRole('button', { name: /Name an officer/ })).not.toHaveTextContent('Checked by');
  fireEvent.click(await screen.findByRole('button', { name: 'Accept (A)' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('l1', { verdict: 'accept' }));
  expect(await screen.findByText('Next: Keep the register')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('ob=l4');
});

it('in document mode, says when nothing is left to check in the document', async () => {
  const lines = [reviewItem({ code: 'l1', title: 'Report frauds' }), reviewItem({ code: 'l2', title: 'Board approval', reviewState: 'reviewed' })];
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: lines, page: 0, size: 20, total: 2 });
  vi.mocked(adminApi.reviewItem).mockImplementation(async (code) => lines.find((x) => x.code === code)!);
  vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'l1', verdict: 'accept', created: [], retired: [] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?document=md-1&ob=l1' });
  fireEvent.click(await screen.findByRole('button', { name: 'Accept (A)' }));
  expect(await screen.findByText('Nothing left to check in this document.')).toBeInTheDocument();
  expect(screen.getByTestId('location')).not.toHaveTextContent('ob=');
});

it('adds a missed duty with N and stays on the line', async () => {
  const add = vi.spyOn(adminApi, 'addDuty').mockResolvedValue({ code: 'ed-md-1-3', verdict: 'add', created: ['ed-md-1-3'], retired: [], message: 'Duty added.' });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  const heading = await screen.findByRole('heading', { name: /Report frauds a/ });
  fireEvent.keyDown(heading, { key: 'n' });
  const form = screen.getByRole('form', { name: 'Add a missed duty' });
  fireEvent.change(within(form).getByLabelText('Must do'), { target: { value: 'Keep fraud records' } });
  fireEvent.change(within(form).getByLabelText("RBI's exact sentence (optional)"), { target: { value: 'Every NBFC shall keep records.' } });
  fireEvent.click(within(form).getByRole('button', { name: 'Add the duty' }));
  await waitFor(() => expect(add).toHaveBeenCalledWith('md-1', { title: 'Keep fraud records', para: '12', plain: undefined, dueText: undefined,
    quote: 'Every NBFC shall keep records.', dutyType: 'process', functions: [], reasonCode: null, note: null }));
  expect(await screen.findByText('New code: ed-md-1-3')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('ob=a');
});

it("shows a pending second check: another editor passes or fails it, never the one who made it", async () => {
  const pending = { ...first, sourceTag: 'SECOND_CHECK_PENDING' as const, reviewState: 'reviewed' as const,
    secondCheck: { state: 'pending' as const, reason: 'edit', by: 'ravi', at: '2026-12-28T06:00:00Z' } };
  vi.mocked(adminApi.reviewItem).mockResolvedValue(pending);
  const verdict = vi.spyOn(adminApi, 'verdict').mockResolvedValue({ code: 'a', verdict: 'second_check_pass', created: [], retired: [] });
  const { unmount } = renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  expect(await screen.findByText('Edited by ravi on 28 Dec 2026, second check pending.')).toBeInTheDocument();
  expect(screen.getAllByText('Edited, second check pending').length).toBeGreaterThan(0);
  expect(screen.queryByRole('button', { name: 'Accept (A)' })).not.toBeInTheDocument();
  expect(screen.getByLabelText('Must do')).toBeDisabled();
  await waitFor(() => expect(screen.getByRole('button', { name: 'Second check: pass' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Second check: pass' }));
  await waitFor(() => expect(verdict).toHaveBeenCalledWith('a', { verdict: 'second_check_pass' }));
  unmount();
  vi.mocked(adminApi.reviewItem).mockResolvedValue({ ...pending, secondCheck: { ...pending.secondCheck, by: 'asha' } });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  expect(await screen.findByText(/You made this change, so another editor checks it\./)).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Second check: pass' })).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Second check: fail' })).toBeDisabled();
});

it('keeps second-check pass and fail off until it knows who is signed in', async () => {
  vi.mocked(adminApi.me).mockReturnValue(new Promise(() => {}));
  vi.mocked(adminApi.reviewItem).mockResolvedValue({ ...first, reviewState: 'reviewed', secondCheck: { state: 'pending', reason: 'edit', by: 'ravi' } });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  expect(await screen.findByRole('button', { name: 'Second check: pass' })).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Second check: fail' })).toBeDisabled();
  expect(screen.getByRole('button', { name: 'Take back' })).toBeEnabled();
});

it("lists the line's history: verdicts, reasons, what changed and the AI checker", async () => {
  vi.mocked(adminApi.history).mockResolvedValue({ code: 'a', lockedFields: ['due'], items: [
    { id: 2, verdict: 'edit', reasonLabel: 'Wrong date or number', note: 'RBI says 21 days.', actor: 'asha', at: '2026-12-28T06:00:00Z',
      changes: { due: { before: 'within 14 days', after: 'within 21 days' } } },
    { id: 1, verdict: 'accept', actor: 'ravi', at: '2026-12-20T06:00:00Z', note: 'Checked before review verdicts were recorded.' },
  ], aiChecks: [{ verdict: 'does_not_support', reason: 'The sentence names the Board.', model: 'claude', at: '2026-12-27T06:00:00Z' }] });
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  const section = (await screen.findByRole('heading', { name: 'History' })).closest('section')!;
  expect(await within(section).findByText('Edited by asha · 28 Dec 2026')).toBeInTheDocument();
  expect(within(section).getByText('Locked from AI re-reads: By when.')).toBeInTheDocument();
  expect(within(section).getByText('By when: within 14 days → within 21 days')).toBeInTheDocument();
  expect(within(section).getByText('RBI says 21 days.')).toBeInTheDocument();
  expect(within(section).getByText('Accepted by ravi · 20 Dec 2026')).toBeInTheDocument();
  expect(within(section).getByText('AI checker: does not support')).toBeInTheDocument();
});

it('still accepts on an older server with no verdicts, through the old review endpoint', async () => {
  vi.spyOn(adminApi, 'verdict').mockRejectedValue(new ApiError(404, 'Not found'));
  vi.mocked(adminApi.history).mockRejectedValue(new ApiError(404, 'Not found'));
  const mark = vi.spyOn(adminApi, 'setReviewed').mockResolvedValue({});
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  expect(await screen.findByText("This server doesn't keep a review record yet.")).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Accept (A)' }));
  await waitFor(() => expect(mark).toHaveBeenCalledWith('a', true));
  expect(await screen.findByText('Accepted.')).toBeInTheDocument();
});
