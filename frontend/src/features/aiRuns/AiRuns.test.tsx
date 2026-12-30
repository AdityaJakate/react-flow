import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { adminApi, type AiRun, type CandidatesDiff } from '../../api/admin';
import { ApiError } from '../../api/client';
import { CONFIRM_ARM_MS } from '../../components/ui';
import { renderPage } from '../../test/render';
import { AiRunsCard } from './AiRunsCard';
import { CandidatesCard } from './CandidatesCard';
import { droppedCount, droppedReasonsText, diffCountsText, isWaiting, keptText, modelText, promoteBody, promoteTitle, shadowFate } from './aiRuns';

const RUNS: AiRun[] = [
  { id: 2, job: 'ai-simplify', provider: 'anthropic', model: 'claude-sonnet-5-6', promptVersion: '8', startedAt: '2026-12-28T04:00:00Z',
    finishedAt: '2026-12-28T04:01:00Z', outcome: 'Done', dutiesReturned: 14, dutiesKept: 12, dutiesDroppedReasons: { 'ambiguous citation': 2 } },
  { id: 1, job: 'ai-simplify', model: 'claude-sonnet-5-6', promptVersion: '7', startedAt: '2026-12-20T04:00:00Z', outcome: 'Unchanged', shadow: true,
    stoppedEarly: 'monthly AI budget reached', promotedAt: '2026-12-21T04:00:00Z' },
  { id: 0, job: 'ai-simplify', startedAt: '2026-12-19T04:00:00Z', outcome: 'Failed', error: 'The AI service did not answer.' },
];
const DIFF: CandidatesDiff = {
  aiRunId: 2, ranAt: '2026-12-28T04:00:00Z', model: 'claude-sonnet-5-6', promptVersion: '8',
  added: [{ title: 'Report frauds to RBI', address: 'Ch IV, 2(1)(b)', plain: 'Report each fraud within 14 days.' }],
  changed: [{ code: 'kyc-3', live: { code: 'kyc-3', title: 'Keep records' }, candidate: { code: 'kyc-3', title: 'Keep KYC records', para: '5.1' },
    fields: { title: { old: 'Keep records', new: 'Keep KYC records' } } }],
  removed: [{ code: 'kyc-9', title: 'Old duty', para: '9' }],
};
const EMPTY: CandidatesDiff = { added: [], changed: [], removed: [] };

beforeEach(() => vi.useFakeTimers({ toFake: ['Date'] }));
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); act(() => toast.dismiss()); });
const wait = (ms: number) => act(() => { vi.advanceTimersByTime(ms); });

it('words a run\'s model, duties kept and dropped', () => {
  expect(modelText(RUNS[0])).toBe('anthropic · claude-sonnet-5-6');
  expect(modelText({})).toBe('—');
  expect(keptText(RUNS[0])).toBe('12 of 14');
  expect(keptText({ dutiesKept: 3 })).toBe('3');
  expect(droppedCount(RUNS[0])).toBe(2);
  expect(droppedCount({ dutiesReturned: 5, dutiesKept: 4 })).toBe(1);
  expect(droppedCount({})).toBeUndefined();
  expect(droppedReasonsText({ dutiesDroppedReasons: { 'no quote': 1, 'ambiguous citation': 3, other: 0 } })).toBe('3 ambiguous citation, 1 no quote');
  expect(diffCountsText(DIFF)).toBe('1 added, 1 changed, 1 removed');
  expect(promoteTitle(DIFF)).toBe('Promote 3 changes to the register?');
  expect(promoteBody(DIFF)).toMatch(/summary, what changed and penalty notes are replaced/);
  expect(shadowFate(RUNS[1])).toBe('Promoted 21 Dec 2026');
  expect(shadowFate({ discardedAt: '2026-12-22T04:00:00Z' })).toBe('Discarded 22 Dec 2026');
  expect(shadowFate(RUNS[0])).toBeUndefined();
  expect(isWaiting(EMPTY)).toBe(false);
  expect(isWaiting({ ...EMPTY, aiRunId: 7 })).toBe(true);
});

it('lists AI runs newest first with date, job, model, prompt version, outcome, kept and dropped', async () => {
  vi.spyOn(adminApi, 'aiRuns').mockResolvedValue(RUNS);
  renderPage(<AiRunsCard code="kyc" />);
  const table = await screen.findByRole('table', { name: 'AI runs on this document, newest first' });
  const headers = within(table).getAllByRole('columnheader').map((h) => h.textContent);
  expect(headers).toEqual(['Date', 'Job', 'Model', 'Prompt version', 'Outcome', 'Duties kept', 'Dropped']);
  const [, first, second, third] = within(table).getAllByRole('row');
  expect(first).toHaveTextContent('anthropic · claude-sonnet-5-6');
  expect(first).toHaveTextContent('Done');
  expect(first).toHaveTextContent('12 of 14');
  expect(first).toHaveTextContent('22 ambiguous citation');
  expect(second).toHaveTextContent('Shadow');
  expect(second).toHaveTextContent('Unchanged');
  expect(second).toHaveTextContent('Stopped early: monthly AI budget reached');
  expect(second).toHaveTextContent('Promoted 21 Dec 2026');
  expect(third).toHaveTextContent('Failed');
  expect(third).toHaveTextContent('The AI service did not answer.');
});

it('shows a document read chapter by chapter as one run, its chapter calls under it on request', async () => {
  vi.spyOn(adminApi, 'aiRuns').mockResolvedValue([
    { id: 12, job: 'ai-simplify-chapter', chunk: 'Chapter IV', parentRunId: 10, startedAt: '2026-12-27T04:02:00Z', outcome: 'Done', dutiesKept: 25, capHit: true },
    { id: 11, job: 'ai-simplify-chapter', chunk: 'Preliminary', parentRunId: 10, startedAt: '2026-12-27T04:01:00Z', outcome: 'Done', dutiesKept: 3 },
    { id: 10, job: 'ai-simplify', promptVersion: '9', startedAt: '2026-12-27T04:00:00Z', outcome: 'Done', dutiesKept: 28, capHit: true },
    { id: 9, job: 'ai-simplify-chapter', chunk: 'Chapter II', parentRunId: 4, startedAt: '2026-12-20T04:00:00Z', outcome: 'Failed' },
  ]);
  renderPage(<AiRunsCard code="kyc" />);
  const table = await screen.findByRole('table', { name: 'AI runs on this document, newest first' });
  // The document run, then a chapter call whose document run isn't listed; never the listed run's calls as runs.
  let rows = within(table).getAllByRole('row').slice(1);
  expect(rows).toHaveLength(2);
  expect(rows[0]).toHaveTextContent('Read by chapter: 2 calls');
  expect(rows[0]).toHaveTextContent('Hit the 25-duty limit in a chapter');
  expect(rows[1]).toHaveTextContent('Chapter II');
  const toggle = within(rows[0]).getByRole('button', { name: 'Show the calls' });
  expect(toggle).toHaveAttribute('aria-expanded', 'false');
  fireEvent.click(toggle);
  rows = within(table).getAllByRole('row').slice(1);
  expect(rows.map((r) => r.querySelector('td:nth-child(2)')?.firstChild?.textContent)).toEqual(['ai-simplify', 'Preliminary', 'Chapter IV', 'Chapter call: Chapter II']);
  expect(within(rows[0]).getByRole('button', { name: 'Hide the calls' })).toHaveAttribute('aria-expanded', 'true');
});

it("says so when the server doesn't keep AI runs", async () => {

  vi.spyOn(adminApi, 'aiRuns').mockRejectedValue(new ApiError(404, 'Not found'));
  renderPage(<AiRunsCard code="kyc" />);
  expect(await screen.findByText("This server doesn't keep AI runs yet.")).toBeInTheDocument();
});

it('shows a shadow run as added, changed and removed against the register', async () => {
  vi.spyOn(adminApi, 'candidates').mockResolvedValue(DIFF);
  renderPage(<CandidatesCard code="kyc" />);
  const card = await screen.findByRole('region', { name: 'Shadow run' });
  expect(await within(card).findByText(/Against the live register: 1 added, 1 changed, 1 removed\./)).toBeInTheDocument();
  const added = within(card).getByRole('region', { name: 'Added, 1' });
  expect(added).toHaveTextContent('Report frauds to RBI');
  expect(added).toHaveTextContent('Ch IV, 2(1)(b)');
  const changed = within(card).getByRole('region', { name: 'Changed, 1' });
  expect(changed).toHaveTextContent('Now: Keep records');
  expect(changed).toHaveTextContent('Shadow: Keep KYC records');
  expect(within(card).getByRole('region', { name: 'Removed, 1' })).toHaveTextContent('Old duty');
});

it('says when no shadow run is waiting, with no buttons', async () => {
  vi.spyOn(adminApi, 'candidates').mockResolvedValue(EMPTY);
  renderPage(<CandidatesCard code="kyc" />);
  expect(await screen.findByText(/No shadow run is waiting for this document/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Promote' })).not.toBeInTheDocument();
});

it('offers Promote and Discard for a waiting shadow run that changes no duty', async () => {
  vi.spyOn(adminApi, 'candidates').mockResolvedValue({ ...EMPTY, aiRunId: 7, model: 'claude-sonnet-5-6' });
  renderPage(<CandidatesCard code="kyc" />);
  expect(await screen.findByText(/Against the live register: no duty differs\./)).toBeInTheDocument();
  expect(screen.queryByText(/No shadow run is waiting/)).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Discard' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Promote' }));
  const ask = await screen.findByRole('alertdialog', { name: 'Promote this shadow run?' });
  expect(ask).toHaveTextContent('No duty changes.');
  expect(ask).toHaveTextContent("The document's summary, what changed and penalty notes are replaced by this run's too.");
});

it('promotes after a confirm in a toast, says so and reads the panel again', async () => {
  const candidates = vi.spyOn(adminApi, 'candidates').mockResolvedValue(DIFF);
  const promote = vi.spyOn(adminApi, 'promoteCandidates').mockResolvedValue({ added: 1, changed: 1, removed: 1 });
  renderPage(<CandidatesCard code="kyc" />);
  fireEvent.click(await screen.findByRole('button', { name: 'Promote' }));
  const ask = await screen.findByRole('alertdialog', { name: 'Promote 3 changes to the register?' });
  expect(ask).toHaveTextContent('Codes stay the same where a duty matches one in the register.');
  candidates.mockResolvedValue(EMPTY);
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Promote' }));
  await waitFor(() => expect(promote).toHaveBeenCalledWith('kyc'));
  expect(await screen.findByText('Promoted to the register.')).toBeInTheDocument();
  expect(await screen.findByText(/No shadow run is waiting/)).toBeInTheDocument();
  // The buttons are gone, so focus is on the card, not lost.
  expect(screen.getByRole('region', { name: 'Shadow run' })).toHaveFocus();
});

it('discards nothing on Cancel, and discards after a confirm', async () => {
  vi.spyOn(adminApi, 'candidates').mockResolvedValue(DIFF);
  const discard = vi.spyOn(adminApi, 'discardCandidates').mockResolvedValue({ discarded: 3 });
  renderPage(<CandidatesCard code="kyc" />);
  const button = await screen.findByRole('button', { name: 'Discard' });
  button.focus();
  fireEvent.click(button);
  fireEvent.click(within(await screen.findByRole('alertdialog', { name: "Discard this shadow run's answers?" })).getByRole('button', { name: 'Cancel' }));
  await waitFor(() => expect(button).toHaveFocus());
  expect(discard).not.toHaveBeenCalled();
  fireEvent.click(button);
  const open = (el: HTMLElement) => el.closest('.Toastify__toast')?.getAttribute('data-in') !== 'false';
  await waitFor(() => expect(screen.getAllByRole('alertdialog').filter(open)).toHaveLength(1));
  const ask = screen.getAllByRole('alertdialog').filter(open)[0];
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Discard' }));
  await waitFor(() => expect(discard).toHaveBeenCalledWith('kyc'));
  expect(await screen.findByText('Shadow run discarded.')).toBeInTheDocument();
});

it("says why a promote didn't work", async () => {
  vi.spyOn(adminApi, 'candidates').mockResolvedValue(DIFF);
  vi.spyOn(adminApi, 'promoteCandidates').mockRejectedValue(new ApiError(409, 'The register changed since this run.'));
  renderPage(<CandidatesCard code="kyc" />);
  fireEvent.click(await screen.findByRole('button', { name: 'Promote' }));
  const ask = await screen.findByRole('alertdialog');
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Promote' }));
  expect(await screen.findByText("Couldn't promote the shadow run.")).toBeInTheDocument();
  expect(screen.getByText('The register changed since this run.')).toBeInTheDocument();
});
