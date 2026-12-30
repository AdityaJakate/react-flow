import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { ImpactNote } from '../api/types';
import { ProfileProvider } from '../features/profile/profile';
import { documentSummary, impactNote, matchReason, obligation } from '../test/fixtures';
import { ImpactNotePage } from './ImpactNotePage';

function open(note: ImpactNote) {
  const spy = vi.spyOn(api, 'impact').mockResolvedValue(note);
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider>
        <MemoryRouter initialEntries={[`/documents/${note.document.code}/impact`]}>
          <Routes><Route path="/documents/:code/impact" element={<ImpactNotePage />} /></Routes>
        </MemoryRouter>
      </ProfileProvider>
    </QueryClientProvider>,
  );
  return spy;
}

const section = (name: RegExp | string) => screen.getByRole('heading', { name }).closest('section')!;

const full = impactNote({
  department: 'Department of Regulation',
  amends: [{ document: { code: 'md-gold', title: 'Gold Loan Directions, 2025', issuedOn: '2025-04-01' }, type: 'Master Direction',
             status: 'In force, amended 22 Dec 2026', statusKind: 'AMENDED', relation: 'Changes', paragraphs: ['3', '5', '7(2)'] }],
  effectiveDates: { effective: 'With effect from April 1, 2027', effectiveOn: '2027-04-01', paragraphs: [{ para: '7(2)', from: '2027-10-01' }],
                    takesEffect: [{ obligationCode: 't1', title: 'New LTV limits take effect', on: '2027-04-01' }] },
  applies: 'partly',
  matchReasons: [matchReason(), matchReason({ attr: 'layer', question: 'Layer', yourAnswer: 'Base Layer', ruleNeeds: 'Upper Layer', met: false, scope: 'chapter' })],
  answersUsed: [{ attr: 'entityType', question: 'Entity type', answer: 'NBFC' }, { attr: 'layer', question: 'Layer', answer: 'Base Layer' }],
  textChanges: { comparisons: [{ document: { code: 'md-gold', title: 'Gold Loan Directions, 2025', issuedOn: '2025-04-01' },
    sourceTag: { kind: 'REVIEWED' }, rows: [
      { para: '3', kind: 'Rewritten', oldText: 'LTV of 75 per cent', newText: 'LTV of 85 per cent', attributed: true },
      { para: '19', kind: 'Rewritten', newText: 'New text', attributed: false },
    ] }] },
  obligations: {
    added: [{ obligation: obligation({ code: 'o1', documentCode: 'n-1', title: 'Get Board approval for the LTV policy', sourceTag: { kind: 'AI_UNCHECKED' }, due: { kind: 'ongoing' } }),
              changedAt: '2026-12-22T00:00:00Z', effectiveFrom: '2027-04-01', appliesToYou: false }],
    changed: [{ obligation: obligation({ code: 'o2', documentCode: 'n-1', title: 'Report gold loan portfolio', source: 'ai', sourceTag: { kind: 'REVIEWED', reviewedBy: 'Priya' } }),
                changedAt: '2026-12-22T00:00:00Z', fields: { due: { old: 'a', new: 'b' } } }],
    retired: [{ obligation: obligation({ code: 'o3', title: 'Old bullet repayment cap', successor: { kind: 'dropped_by_rbi', on: '2026-12-22' } }), changedAt: '2026-12-22T00:00:00Z' }],
  },
  boardApproval: { found: true, tag: { kind: 'OUR_MAPPING' }, basis: [{ code: 'o1', title: 'Get Board approval for the LTV policy', para: '5', sourceTag: { kind: 'AI_UNCHECKED' }, matched: 'Board' }] },
  reportingToRbi: { found: true, tag: { kind: 'OUR_MAPPING' }, basis: [{ code: 'o9', title: 'Report LTV breaches to RBI', sourceTag: { kind: 'REVIEWED' }, matched: 'report to RBI' }] },
  aiParts: true, summary: ['Raises the LTV limit.'], summaryKind: 'ai', whatChanged: 'LTV goes up.', textReadOn: '2026-12-23',
});

beforeEach(() => { localStorage.clear(); vi.restoreAllMocks(); });

it('shows the instrument, what it amends and when it takes effect', async () => {
  open(full);
  await screen.findByRole('heading', { name: 'Impact note' });
  const s = section('The instrument');
  expect(within(s).getByRole('link', { name: 'Gold Loan Amendment Directions, 2026' })).toHaveAttribute('href', '/documents/n-1');
  expect(within(s).getByText('RBI/2026-27/330, issued 22 Dec 2026')).toBeInTheDocument();
  expect(within(s).getByText('Department of Regulation')).toBeInTheDocument();
  expect(within(s).getByRole('link', { name: 'Gold Loan Directions, 2025' }).closest('li')).toHaveTextContent('Changes Gold Loan Directions, 2025: paragraphs 3, 5, 7(2)');
  expect(within(s).getByText('In force from 1 Apr 2027')).toBeInTheDocument();
  expect(within(s).getByText('Paragraph 7(2) from 1 Oct 2027')).toBeInTheDocument();
  expect(within(s).getByText('1 Apr 2027: New LTV limits take effect')).toBeInTheDocument();
  expect(within(s).getByText(/With effect from April 1, 2027/)).toBeInTheDocument();
});

it('says whether it applies, with the answers behind it', async () => {
  open(full);
  const s = (await screen.findByRole('heading', { name: 'Does it apply to you?' })).closest('section')!;
  expect(within(s).getByText('Partly')).toHaveAttribute('aria-current', 'true');
  expect(within(s).getByText('Yes')).not.toHaveAttribute('aria-current');
  expect(within(s).getByText('Based on your answers: NBFC, Base Layer.')).toBeInTheDocument();
  expect(within(s).getByText('Layer: you answered Base Layer. Some chapters need Upper Layer.')).toBeInTheDocument();
});

it('shows the text changes with who wrote them, and where text is missing', async () => {
  open(full);
  const s = (await screen.findByRole('heading', { name: 'What changes' })).closest('section')!;
  expect(within(s).getByText('LTV of 75 per cent')).toBeInTheDocument();
  expect(within(s).getByText('LTV of 85 per cent')).toHaveAttribute('data-label', 'From 1 Apr 2027');
  expect(within(s).getByText("Not stored here. Read paragraph 19 on RBI's page.")).toBeInTheDocument();
  expect(within(s).getByText('May come from another amendment.')).toBeInTheDocument();
  expect(within(s).getByText('Checked by an editor')).toBeInTheDocument();
});

it('lists the duties added, changed and retired, AI ones marked but kept for print', async () => {
  open(full);
  const s = (await screen.findByRole('heading', { name: 'Obligations' })).closest('section')!;
  expect(within(s).getByText('AI wrote 2 of these. 1 of 2 checked by an editor so far.')).toBeInTheDocument();
  const added = within(s).getByRole('region', { name: '1 added' });
  expect(within(added).getByRole('link', { name: 'Get Board approval for the LTV policy' }))
    .toHaveAttribute('href', '/documents/n-1?tab=obligations#ob-o1');
  expect(within(added).getByText('AI draft · not checked')).toBeInTheDocument();
  expect(within(added).getByText('From 1 Apr 2027')).toBeInTheDocument();
  expect(within(added).getByText('Not matched by your answers: check')).toBeInTheDocument();
  expect(within(s).getByRole('region', { name: '1 changed' })).toHaveTextContent('Changed: due rule');
  expect(within(s).getByRole('region', { name: '1 retired' })).toHaveTextContent('Old bullet repayment cap');
  expect(within(s).getByRole('region', { name: '1 retired' })).toHaveTextContent('Dropped by RBI on 22 Dec 2026');
  expect(document.querySelector('.is-ai-unchecked')).toBeNull();
});

it('gives our reading of Board approval and reporting to RBI', async () => {
  open(full);
  const s = (await screen.findByRole('heading', { name: 'Board and RBI' })).closest('section')!;
  expect(within(s).getByText(/Board approval needed:/).closest('p')).toHaveTextContent('Board approval needed: Yes Our mapping');
  expect(within(s).getByText(/Reporting to RBI:/).closest('p')).toHaveTextContent('Reporting to RBI: Yes Our mapping');
  expect(within(s).getByRole('link', { name: 'Get Board approval for the LTV policy' }).closest('li')).toHaveTextContent('para 5');
});

it('links a duty behind a signal to the document that holds it', async () => {
  const amended = { ...full.obligations.changed[0], obligation: { ...full.obligations.changed[0].obligation, code: 'o9', documentCode: 'md-gold' } };
  open({ ...full, obligations: { ...full.obligations, changed: [amended] } });
  const s = (await screen.findByRole('heading', { name: 'Board and RBI' })).closest('section')!;
  expect(within(s).getByRole('link', { name: 'Report LTV breaches to RBI' })).toHaveAttribute('href', '/documents/md-gold?tab=obligations#ob-o9');
  expect(within(s).getByRole('link', { name: 'Get Board approval for the LTV policy' })).toHaveAttribute('href', '/documents/n-1?tab=obligations#ob-o1');
});

it('marks it as a draft top and bottom, prints, and ends with the independence line', async () => {
  const print = vi.spyOn(window, 'print').mockImplementation(() => {});
  open(full);
  await screen.findByRole('heading', { name: 'Impact note' });
  expect(screen.getAllByText('Draft, not a compliance determination')).toHaveLength(2);
  expect(screen.getByText(/Impact note · .* · Draft, not a compliance determination/)).toHaveClass('print-only');
  fireEvent.click(screen.getByRole('button', { name: 'Print or save as PDF' }));
  expect(print).toHaveBeenCalled();
  expect(screen.getByText(/RBI text read on 23 Dec 2026/)).toBeInTheDocument();
  expect(screen.getByText('AI parts are marked. Made on 26 Dec 2026.')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: /In short/ })).toHaveTextContent('AI draft · not checked');
});

it('asks for an entity type, and says when there is nothing to compare', async () => {
  open(impactNote());
  expect(await screen.findByText(/Choose your entity type to see this/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Your entity' })).toHaveAttribute('href', '/setup');
  expect(screen.getByText('No earlier text stored to compare')).toBeInTheDocument();
  expect(screen.getByText('Department not stated')).toBeInTheDocument();
  expect(screen.getByText(/Board approval needed:/).closest('p')).toHaveTextContent('None found in the text');
  expect(screen.queryByText(/Impact notes are made for/)).not.toBeInTheDocument();
  expect(screen.queryByText(/AI parts are marked/)).not.toBeInTheDocument();
});

it('says impact notes are made for notifications when it is another kind of document', async () => {
  open(impactNote({ document: documentSummary({ type: 'Master Direction' }) }));
  expect(await screen.findByText(/Impact notes are made for notifications and amendments. This is a master direction/)).toBeInTheDocument();
});

it('sends the saved profile', async () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC', layer: 'Base Layer' }));
  const spy = open(impactNote());
  await screen.findByRole('heading', { name: 'Impact note' });
  expect(spy).toHaveBeenCalledWith('n-1', { entityType: 'NBFC', layer: 'Base Layer' });
});
