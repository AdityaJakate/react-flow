import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi, type ReviewStats } from '../../api/admin';
import { renderPage } from '../../test/render';
import { reviewItem } from '../../test/reviewFixtures';
import { AdminChecksPage } from './AdminChecksPage';

const pending = reviewItem({ code: 'p1', title: 'Report frauds within 21 days', address: 'Ch IV, 2(1)(b)', secondCheck: { state: 'pending', reason: 'edit', by: 'ravi', at: '2026-12-28T06:00:00Z' } });
const sampled = reviewItem({ code: 'u1', title: 'Keep records for five years', reviewState: 'reviewed', storedQuote: 'shall keep records', paragraphs: [], documentCode: 'md-9' });
const stats: ReviewStats = {
  editors: 1,
  types: [{ dutyType: 'return', accepted: 40, audited: 12, auditErrors: 1, errorRate: 8.3, audited30: 12, errors30: 1, errorRate30: 8.3, mode: 'full',
    pendingSecondChecks: 5, why: 'Full second checks until 100 lines are audited (12 so far).' },
  { dutyType: 'unsorted', accepted: 0, audited: 0, auditErrors: 0, errorRate: null, audited30: 0, errors30: 0, errorRate30: null, mode: 'full', pendingSecondChecks: 0 }],
  batch: { enabled: false, batchesAccepted: 3, audited30: 4, errors30: 1, errorRate30: 25, reason: 'Batch accept is off: 1 of 4 batch lines had errors (25.0%, over 3%).' },
  openAudits: 7,
  rules: { auditPercent: 10, highRiskAuditPercent: 25, batchAuditPercent: 20, sampleAfterAudited: 100, maxErrorRatePercent: 2, batchMaxErrorRatePercent: 3 },
};

beforeEach(() => {
  vi.spyOn(adminApi, 'secondChecks').mockResolvedValue({ items: [pending], page: 0, size: 50, total: 1, yours: 2, editors: 1,
    note: 'Only one editor account exists, so these lines stay pending until a second editor signs in.' });
  vi.spyOn(adminApi, 'auditQueue').mockResolvedValue({ items: [{ id: 31, sampleKind: 'batch', sampledAt: '2026-12-27T06:00:00Z', duty: sampled }], page: 0, size: 20, total: 3, hiddenYours: 1 });
  vi.spyOn(adminApi, 'reviewStats').mockResolvedValue(stats);
});
afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });

it('lists the second checks waiting for you, with the one-editor note and your own count', async () => {
  renderPage(<AdminChecksPage />, { path: '/admin/checks' });
  expect(await screen.findByRole('link', { name: 'Report frauds within 21 days' })).toHaveAttribute('href', '/admin/review?ob=p1');
  expect(screen.getByText('Edited by ravi on 28 Dec 2026, second check pending.')).toBeInTheDocument();
  expect(screen.getByText(/Only one editor account exists/)).toBeInTheDocument();
  expect(screen.getByText('2 of your own changes wait for another editor.')).toBeInTheDocument();
  expect(screen.getByRole('tab', { name: /Blind audit/ })).toHaveTextContent('3');
});

it('audits one sampled line at a time: pass, or fail with a reason', async () => {
  const audit = vi.spyOn(adminApi, 'audit').mockResolvedValue({ id: 31, code: 'u1', verdict: 'fail', reopened: ['u1', 'u2'], batchReopened: true, message: 'The line is back in the queue.' });
  renderPage(<AdminChecksPage />, { path: '/admin/checks?tab=audit' });
  const card = (await screen.findByRole('heading', { name: 'Audit: Keep records for five years' })).closest('section')!;
  expect(within(card).getByText(/Batch-accepted line · sampled 27 Dec 2026/)).toBeInTheDocument();
  expect(screen.getByText('1 sampled line is yours, so another editor audits it.')).toBeInTheDocument();
  fireEvent.click(within(card).getByRole('button', { name: 'Fail…' }));
  fireEvent.click(within(card).getByRole('button', { name: 'Fail the audit' }));
  expect(within(card).getByLabelText('What is wrong')).toHaveAccessibleDescription(/Pick a reason first/);
  expect(audit).not.toHaveBeenCalled();
  fireEvent.change(within(card).getByLabelText('What is wrong'), { target: { value: 'wrong_paragraph' } });
  fireEvent.click(within(card).getByRole('button', { name: 'Fail the audit' }));
  await waitFor(() => expect(audit).toHaveBeenCalledWith(31, { verdict: 'fail', reasonCode: 'wrong_paragraph' }));
  expect(await screen.findByText('The whole batch reopened: 2 lines.')).toBeInTheDocument();
});

it('passes an audit in one press', async () => {
  const audit = vi.spyOn(adminApi, 'audit').mockResolvedValue({ id: 31, code: 'u1', verdict: 'pass', reopened: [], batchReopened: false });
  renderPage(<AdminChecksPage />, { path: '/admin/checks?tab=audit' });
  fireEvent.click(await screen.findByRole('button', { name: 'Pass: the line is right' }));
  await waitFor(() => expect(audit).toHaveBeenCalledWith(31, { verdict: 'pass' }));
  expect(await screen.findByText('Audit passed.')).toBeInTheDocument();
});

it('shows audit errors per duty type, batch accept and the rules', async () => {
  renderPage(<AdminChecksPage />, { path: '/admin/checks?tab=stats' });
  const table = await screen.findByRole('table', { name: 'Accepted lines, audits and errors by duty type' });
  const row = within(table).getByText('Return').closest('tr')!;
  expect(row).toHaveTextContent('12 (1 error)');
  expect(row).toHaveTextContent('8.3%');
  expect(row).toHaveTextContent('Full second checks');
  expect(row).toHaveTextContent('Full second checks until 100 lines are audited (12 so far).');
  expect(within(table).getByText('Unsorted').closest('tr')).toHaveTextContent('None audited');
  expect(screen.getByText(/Batch accept is off: 1 of 4 batch lines had errors/)).toBeInTheDocument();
  expect(screen.getByText(/A blind audit takes 10% of accepted lines/)).toBeInTheDocument();
});

it('says so on an older server', async () => {
  vi.mocked(adminApi.secondChecks).mockRejectedValue(new ApiError(404, 'Not found'));
  renderPage(<AdminChecksPage />, { path: '/admin/checks' });
  expect(await screen.findByText("This server doesn't keep second checks and audits yet.")).toBeInTheDocument();
});
