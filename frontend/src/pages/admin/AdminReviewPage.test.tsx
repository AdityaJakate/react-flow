import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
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
afterEach(() => vi.restoreAllMocks());

it('lists the queue with its count and passes the filters to the API', async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  expect(await screen.findByText('214 unchecked')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Report frauds/ })).toBeInTheDocument();
  fireEvent.change(await screen.findByLabelText('Entity type'), { target: { value: 'NBFC' } });
  await waitFor(() => expect(adminApi.reviewQueue).toHaveBeenLastCalledWith({ entityType: 'NBFC', document: undefined, page: 0, size: 20 }));
  expect(screen.getByTestId('location')).toHaveTextContent('entityType=NBFC');
  fireEvent.click(screen.getByRole('switch', { name: 'Only duties with reports' }));
  expect(screen.queryByRole('button', { name: /Keep records/ })).not.toBeInTheDocument();
  expect(screen.getByText('214 unchecked · 1 on this page with reports')).toBeInTheDocument();
});

it("opens a duty with RBI's paragraph beside the AI's words, its heading focused", async () => {
  renderPage(<AdminReviewPage />, { path: '/admin/review' });
  fireEvent.click(await screen.findByRole('button', { name: /Report frauds/ }));
  const heading = await screen.findByRole('heading', { name: /Report frauds a/ });
  expect(heading).toHaveFocus();
  expect(screen.getByTestId('location')).toHaveTextContent('ob=a');
  expect(screen.getByRole('heading', { name: "RBI's text, para 12" })).toBeInTheDocument();
  expect(screen.getByText('Every NBFC shall report frauds within 14 days.')).toBeInTheDocument();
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
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Marked reviewed. Next: Keep records'));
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
  expect(await screen.findByText('Nothing left to check with these filters')).toBeInTheDocument();
});
