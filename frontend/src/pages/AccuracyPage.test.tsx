import { screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import type { PublicAccuracy } from '../api/types';
import { renderPage } from '../test/render';
import { AccuracyPage } from './AccuracyPage';

/** As GET /api/accuracy answers (phase3-api.md, backend B): no gate.checks, the numbers in metrics. */
const FIGURES: PublicAccuracy = {
  measuredOn: '2026-12-28',
  latest: { ranAt: '2026-12-28T05:00:00Z', documentsScored: 12,
    overall: { recall: 92.5, precision: 81, citationAccuracy: 98, clauseAccuracy: null, spanExact: 66.5, meaningKept: 83.1, dueAgreement: 6.3 },
    completeOnly: { recall: 95, precision: null, citationAccuracy: null, clauseAccuracy: null } },
  auditErrorRate30d: 1.4, audited30d: 70,
  linesByLabel: { REVIEWED: 1200, AUTO_CHECKED: 300, AI_UNCHECKED: 18000, RBI_TEXT: 150, OUR_MAPPING: 0 },
  gate: { met: false, reasons: ['3 AI duties cite a paragraph number used in more than one chapter'], line: 'This register is still being checked: …' },
  metrics: { liveObligations: 21000, liveFromNotLiveDocuments: 0, quotesShownNotVerified: 0, quotesNotInText: [], undatedPercent: 3.1,
    undatedTargetPercent: 5, undatedOnTarget: true, ambiguousCitations: 3, hiddenQuotesAwaitingReanchor: 0, documentsCapHit: 1,
    documentsCapHitCodes: ['md-1'], documentsIncomplete: 2, documentsIncompleteCodes: ['md-1', 'md-2'], openDutySentences: 9 },
  reportsThisMonth: { received: 4, beingChecked: 0, fixed: 2, noChange: 1, topType: 'who_it_covers', topTypeLabel: null },
  labelledByAi: true, computedAt: '2026-12-29T06:00:00Z',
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
  expect(stats).toHaveTextContent('Citations to the right paragraph98%Target 98% or more');
  // Clause-level accuracy is null until the register's quotes carry clauses, so it has no card yet.
  expect(stats).not.toHaveTextContent('Citations to the right clause');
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
    'Met: 0 duties from documents that no longer apply',
    "Met: 0 quotes shown that aren't RBI's exact sentence",
    "Met: 0 stored quotes not found in RBI's text",
    'Met: 3.1% of duties undated · target under 5%',
    'Not met: 3 citations match more than one paragraph',
    "Met: 0 quotes hidden until they are matched to RBI's text again",
    'Not met: 1 document whose AI reading hit the 25-duty limit',
    'Not met: 2 documents marked extraction incomplete',
  ]);
  expect(screen.getByText('The email waits until every check is green.')).toBeInTheDocument();
});

it('says the reports of the month and the independence line', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue(FIGURES);
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  expect(await screen.findByText('4 received · 2 fixed · 1 no change, with the reason · most common: Who it covers')).toBeInTheDocument();
  expect(screen.getByText("RBI Simplify is independent of the Reserve Bank of India. RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
});

it('shows clause-level citations as a card of its own once measured', async () => {
  vi.spyOn(api, 'accuracy').mockResolvedValue({ ...FIGURES, latest: { ...FIGURES.latest!, overall: { ...FIGURES.latest!.overall, clauseAccuracy: 61 } } });
  renderPage(<AccuracyPage />, { path: '/accuracy' });
  const stats = await screen.findByRole('region', { name: 'Scores against targets' });
  expect(stats).toHaveTextContent('Citations to the right paragraph98%');
  expect(stats).toHaveTextContent('Citations to the right clause61%Where the hand-checked duty names a clause · no target yet');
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
