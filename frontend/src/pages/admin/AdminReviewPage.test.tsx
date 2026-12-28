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
  expect(toggle).toHaveAccessibleDescription('A duty has reports when a reader pressed Report an error on it. New and done reports both count.');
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
  const set = vi.spyOn(adminApi, 'setReviewed').mockResolvedValue({});
  renderPage(<AdminReviewPage />, { path: '/admin/review?state=reviewed&ob=r' });
  expect(await screen.findByText('Checked by asha on 12 Dec 2026.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Take review back' }));
  expect(await screen.findByText('Review taken back. The duty is under To check again.')).toBeInTheDocument();
  expect(set).toHaveBeenCalledWith('r', false);
  expect(screen.getByTestId('location')).toHaveTextContent('ob=s');
});

it("says so when a review can't be taken back", async () => {
  const done = reviewItem({ code: 'r', title: 'Board approval', reviewState: 'reviewed' });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(done);
  vi.spyOn(adminApi, 'setReviewed').mockRejectedValue(new ApiError(500, 'Boom'));
  renderPage(<AdminReviewPage />, { path: '/admin/review?state=reviewed&ob=r' });
  fireEvent.click(await screen.findByRole('button', { name: 'Take review back' }));
  expect(await screen.findByText("Couldn't take the review back. Try again.")).toBeInTheDocument();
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

it('marks reviewed, opens the next duty and says so', async () => {
  const mark = vi.spyOn(adminApi, 'setReviewed').mockResolvedValue({});
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.click(await screen.findByRole('button', { name: 'Mark reviewed' }));
  await waitFor(() => expect(screen.getByText('Marked reviewed.')).toBeInTheDocument());
  expect(screen.getByText('Next: Keep records')).toBeInTheDocument();
  expect(mark).toHaveBeenCalledWith('a', true);
  expect(screen.getByTestId('location')).toHaveTextContent('ob=b');
  expect(await screen.findByRole('heading', { name: /Keep records b/ })).toHaveFocus();
});

it('saves the duty type and who', async () => {
  const classify = vi.spyOn(adminApi, 'classify').mockResolvedValue({});
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=a' });
  fireEvent.change(await screen.findByLabelText('Duty type'), { target: { value: 'return' } });
  fireEvent.click(screen.getByRole('checkbox', { name: 'Chief Compliance Officer (CCO)' }));
  fireEvent.click(screen.getByRole('button', { name: 'Save duty type and who' }));
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Saved'));
  expect(classify).toHaveBeenCalledWith('a', 'return', ['cco']);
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
  fireEvent.click(await screen.findByRole('button', { name: 'Mark done' }));
  await waitFor(() => expect(done).toHaveBeenCalledWith(7, 'done'));
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Report marked done'));
});

it('says when nothing is left with these filters', async () => {
  vi.mocked(adminApi.reviewQueue).mockResolvedValue({ items: [], page: 0, size: 20, total: 0 });
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  expect(await screen.findByText('Nothing left to check with these filters.')).toBeInTheDocument();
});

it('marks reviewed a duty opened from Reports that is not on this page: the detail closes, with no Next', async () => {
  const elsewhere = reviewItem({ code: 'far', title: 'Report cyber incidents' });
  vi.mocked(adminApi.reviewItem).mockResolvedValue(elsewhere);
  const mark = vi.spyOn(adminApi, 'setReviewed').mockResolvedValue({});
  renderPage(<AdminReviewPage />, { path: '/admin/review?ob=far' });
  await screen.findByRole('heading', { name: /Report cyber incidents far/ });
  fireEvent.click(screen.getByRole('button', { name: 'Mark reviewed' }));
  const toastText = await screen.findByText('Marked reviewed.');
  expect(mark).toHaveBeenCalledWith('far', true);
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
