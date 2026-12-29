import { screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import type { PublicAccuracy } from '../api/types';
import { renderPage } from '../test/render';
import { AccuracyPage } from './AccuracyPage';

const FIGURES: PublicAccuracy = {
  measuredOn: '2026-12-28',
  latest: { ranAt: '2026-12-28T05:00:00Z', overall: { recall: 92.5, precision: 81, citationAccuracy: 98 }, completeOnly: { recall: 95 } },
  auditErrorRate30d: 1.4,
  linesByLabel: { REVIEWED: 1200, AUTO_CHECKED: 300, AI_UNCHECKED: 18000 },
  gate: { met: false, reasons: [], line: '', checks: [
    { key: 'liveFromNotLiveDocuments', label: 'Duties of documents that no longer apply', value: 0, target: '0', met: true },
    { key: 'ambiguousCitations', label: 'Citations that fit more than one paragraph', value: 3, target: '0', met: false },
  ] },
  reportsThisMonth: { received: 4, fixed: 2, noChange: 1, topType: 'who_it_covers' },
  labelledByAi: true,
};

afterEach(() => vi.restoreAllMocks());

it('shows the scores against their targets, the audit rate and the AI-labelled line', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue(FIGURES);
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  expect(await screen.findByRole('heading', { level: 1, name: 'How accurate is RBI Simplify?' })).toBeInTheDocument();
  expect(screen.getByText(/^Measured on 28 Dec 2026 against hand-checked documents/)).toBeInTheDocument();
  const stats = screen.getByRole('region', { name: 'Scores against targets' });
  expect(stats).toHaveTextContent('Duties found (recall)92.5%Target 90% or moreDocuments read in full: 95%');
  expect(stats).toHaveTextContent('Duties that are right (precision)81%Target 95% or more');
  expect(stats).toHaveTextContent('Citations to the right clause98%Target 98% or more');
  expect(stats).toHaveTextContent('Audit errors in accepted lines1.4%Over 2% sends that duty type back to second checks');
  expect(screen.getByText('The hand-checked set was labelled by an AI compliance agent, not a person.')).toBeInTheDocument();
});

it('lists lines by label with where each can go, and the weekly email checks with their state in words', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue(FIGURES);
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  const table = await screen.findByRole('table', { name: /Lines in the register by label/ });
  const rows = within(table).getAllByRole('row').slice(1).map((r) => r.textContent);
  expect(rows).toEqual([
    expect.stringMatching(/^Checked by an editor1,200Everywhere, including calendar and eQomply$/),
    'Passed automatic checks · not read by a person300Register and exports, marked; calendar for low-risk types',
    'AI draft · not checked18,000Register only',
    'Edited, second check pendingNot countedRegister only until signed',
  ]);
  const checks = screen.getByRole('list', { name: 'Weekly email checks' });
  expect(within(checks).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    'Met: 0 duties from documents that no longer apply', 'Not met: 3 citations match more than one clause',
  ]);
  expect(screen.getByText('The email waits until every check is green.')).toBeInTheDocument();
});

it('says the reports of the month and the independence line', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue(FIGURES);
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  expect(await screen.findByText('4 received · 2 fixed · 1 no change, with the reason · most common: Who it covers')).toBeInTheDocument();
  expect(screen.getByText("RBI Simplify is independent of the Reserve Bank of India. RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
});

it('leaves the AI line out when a person labelled the set, and says when nothing is audited yet', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue({ ...FIGURES, labelledByAi: false, auditErrorRate30d: null, latest: null });
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  const stats = await screen.findByRole('region', { name: 'Scores against targets' });
  expect(stats).toHaveTextContent('Duties found (recall)Not measured');
  expect(stats).toHaveTextContent('Audit errors in accepted linesNone audited');
  expect(screen.queryByText(/labelled by an AI compliance agent/)).not.toBeInTheDocument();
});

it('says so on an older server that publishes no figures', async () => {
  vi.spyOn(api, 'accuracy').mockRejectedValue(new ApiError(404, 'Not found'));
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  expect(await screen.findByText("These figures aren't published yet")).toBeInTheDocument();
  expect(screen.getByText(/RBI Simplify is independent of the Reserve Bank of India/)).toBeInTheDocument();
});
