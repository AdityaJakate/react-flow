import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi, type AccuracyReport } from '../../api/admin';
import { ApiError } from '../../api/client';
import { renderPage } from '../../test/render';
import { AdminAccuracyPage } from './AdminAccuracyPage';
import { POLL_MS } from './jobs/useJobs';

const REPORT: AccuracyReport = {
  latest: {
    ranAt: '2026-12-28T05:00:00Z',
    overall: { recall: 92.5, precision: 81, citationAccuracy: 98, spanExact: 60.4, meaningKept: 88, dueAgreement: null },
    documents: [
      { code: 'md-13641', title: 'Fraud Risk Management Directions', goldDuties: 40, storedDuties: 37, matched: 35, complete: false,
        scores: { recall: 87.5, precision: 94.6, citationAccuracy: 100, spanExact: 50, meaningKept: 90, dueAgreement: 75 } },
    ],
    labelledBy: ['Compliance expert agent (AI), not a person'],
  },
  goldenFiles: 1,
  gate: { met: false, reasons: ['2 citations fit more than one paragraph.'], line: 'This register is still being checked: 2 ambiguous citations.' },
  metrics: { ambiguousCitations: 2, hiddenQuotesAwaitingReanchor: 0, documentsCapHit: 3 },
};

const tick = (ms: number) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

it('shows the overall scores against their targets', async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue(REPORT);
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  const table = await screen.findByRole('table', { name: 'Hand-check scores against their targets' });
  const row = (name: string) => within(table).getByRole('rowheader', { name: new RegExp(`^${name}`) }).closest('tr')!;
  expect(row('Recall')).toHaveTextContent('92.5%90%On target');
  expect(row('Precision')).toHaveTextContent('81%95%Below target');
  expect(row('Citation accuracy')).toHaveTextContent('98%98%On target');
  expect(row('Exact span')).toHaveTextContent('60.4%None set');
  expect(row('Due agreement')).toHaveTextContent('Not measured');
  expect(screen.getByText('The hand-checked set was labelled by an AI compliance agent, not a person.')).toBeInTheDocument();
  expect(screen.getByText('1 hand-checked document is loaded.')).toBeInTheDocument();
});

it('lists each hand-checked document with its scores', async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue(REPORT);
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  const table = await screen.findByRole('table', { name: 'Hand-check scores per document' });
  expect(within(table).getByRole('link', { name: 'Fraud Risk Management Directions' })).toHaveAttribute('href', '/admin/documents/md-13641');
  expect(within(table).getByText("Part of RBI's text could not be read for the hand-check.")).toBeInTheDocument();
  const row = within(table).getAllByRole('row')[1];
  expect(row).toHaveTextContent('4037');
  // Clause accuracy (phase 3) sits beside citation accuracy and is not measured until quotes carry clauses.
  expect(row).toHaveTextContent('87.5%94.6%100%Not measured50%90%75%');
});

it('lists the trust gate checks, the new ones included', async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue(REPORT);
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  const list = await screen.findByRole('list', { name: 'Trust gate checks' });
  const items = within(list).getAllByRole('listitem').map((li) => li.textContent);
  expect(items).toEqual([
    'Citations that fit more than one paragraphNow: 2Target: 0Not met',
    'Quotes hidden until they are re-anchoredNow: 0Target: 0Met',
    'Documents with exactly 25 AI duties: extraction may be incompleteNow: 3Target: 0Reported only',
  ]);
  expect(screen.getByText(REPORT.gate!.line)).toBeInTheDocument();
});

it('links the incomplete documents to their completeness page', async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue({ ...REPORT, metrics: { documentsCapHit: 0, documentsIncomplete: 1, documentsIncompleteCodes: ['md-12'], openDutySentences: 3 } });
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  const list = await screen.findByRole('list', { name: 'Trust gate checks' });
  const row = within(list).getByText(/Documents marked extraction incomplete/).closest('li')!;
  expect(row).toHaveTextContent('Now: 1 (3 sentences)');
  expect(row).toHaveTextContent('Not met');
  expect(within(row).getByRole('link', { name: 'md-12' })).toHaveAttribute('href', '/admin/documents/md-12/completeness');
});

it('says so before the first score run, and leaves out the AI line when the files name a person', async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue({ latest: null, labelledByAi: false, gate: REPORT.gate });
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  expect(await screen.findByText('No scores yet')).toBeInTheDocument();
  expect(screen.queryByText(/labelled by an AI compliance agent/)).not.toBeInTheDocument();
  expect(screen.getByText('2 citations fit more than one paragraph.')).toBeInTheDocument();
});

it('scores now, reads again while the run goes on, and says when it ends', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  const accuracy = vi.spyOn(adminApi, 'accuracy').mockResolvedValueOnce({ ...REPORT, latest: null })
    .mockResolvedValue({ ...REPORT, latest: null, running: true });
  const score = vi.spyOn(adminApi, 'scoreAccuracy').mockResolvedValue({ ...REPORT, latest: null, running: true });
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  fireEvent.click(await screen.findByRole('button', { name: 'Score now' }));
  await waitFor(() => expect(score).toHaveBeenCalledTimes(1));
  const button = await screen.findByRole('button', { name: 'Scoring…' });
  expect(button).toHaveAttribute('aria-disabled', 'true');
  fireEvent.click(button);
  expect(score).toHaveBeenCalledTimes(1);
  const before = accuracy.mock.calls.length;
  accuracy.mockResolvedValue(REPORT);
  await tick(POLL_MS);
  await waitFor(() => expect(accuracy.mock.calls.length).toBeGreaterThan(before));
  expect(await screen.findByRole('table', { name: 'Hand-check scores against their targets' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Score now' })).not.toHaveAttribute('aria-disabled');
  await waitFor(() => expect(document.querySelector('p[aria-live="polite"]')).toHaveTextContent('Scoring finished. The scores below are new.'));
  // No more reads once it has ended.
  const after = accuracy.mock.calls.length;
  await tick(POLL_MS * 2);
  expect(accuracy.mock.calls.length).toBe(after);
});

it("shows the server's reason when scoring can't start", async () => {
  vi.spyOn(adminApi, 'accuracy').mockResolvedValue(REPORT);
  vi.spyOn(adminApi, 'scoreAccuracy').mockRejectedValue(new ApiError(409, "It's already running."));
  renderPage(<AdminAccuracyPage />, { path: '/admin/accuracy' });
  fireEvent.click(await screen.findByRole('button', { name: 'Score now' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("It's already running.");
});
