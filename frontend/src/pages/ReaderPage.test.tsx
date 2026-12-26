import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { DocumentDetail } from '../api/types';
import { countClick } from '../features/activity/activity';
import { ProfileProvider } from '../features/profile/profile';
import { documentSummary, obligation } from '../test/fixtures';
import { ReaderPage } from './ReaderPage';

vi.mock('../features/activity/activity', () => ({ countClick: vi.fn() }));

const detail = (d: Partial<DocumentDetail> = {}): DocumentDetail => ({
  document: documentSummary({ sourceUrl: 'https://www.rbi.org.in/x' }),
  summary: ['One line'], todos: [], versions: [], links: [], obligations: [], penalties: [], changes: [],
  chapters: [{ code: 'c1', name: 'Chapter I', paragraphs: [{ no: '1', text: 'Text' }] }],
  ...d,
});

function open(d: DocumentDetail, path = '/documents/md-1') {
  vi.spyOn(api, 'document').mockResolvedValue(d);
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes><Route path="/documents/:code" element={<ReaderPage />} /></Routes>
        </MemoryRouter>
      </ProfileProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => { vi.mocked(countClick).mockClear(); localStorage.clear(); });

it('counts one open, the tab pressed, and the way to RBI', async () => {
  open(detail());
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(vi.mocked(countClick).mock.calls).toEqual([['OPEN_DOCUMENT', 'md-1']]);

  fireEvent.click(screen.getByRole('tab', { name: /Summary/ }));
  expect(countClick).toHaveBeenLastCalledWith('OPEN_TAB', 'md-1', 'summary');

  fireEvent.click(screen.getByRole('link', { name: /Open on RBI's website/ }));
  expect(countClick).toHaveBeenLastCalledWith('OPEN_RBI', 'md-1');
  expect(countClick).toHaveBeenCalledTimes(3);
});

it('shows the status and what ended the document', async () => {
  open(detail({ document: documentSummary({ status: 'Superseded', statusKind: 'SUPERSEDED', live: false, statusNote: "Latest on RBI's list",
                                            endedOn: '2024-04-01', endedBy: { code: 'mc-2', title: 'Master Circular 2024', issuedOn: '2024-04-01' } }) }));
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(screen.getByText('Superseded', { selector: '.badge' })).toBeInTheDocument();
  expect(screen.getByText(/^Superseded by/)).toHaveTextContent('Superseded by Master Circular 2024 on 1 Apr 2024.');
  expect(screen.queryByText(/Status note/)).not.toBeInTheDocument();
});

it('says why the duties of an ended document are not in the register, and tags each duty', async () => {
  open(detail({
    document: documentSummary({ status: 'Withdrawn', statusKind: 'WITHDRAWN', live: false }),
    obligations: [
      obligation({ code: 'o1', title: 'Keep records', para: '12', quote: 'shall keep records', quoteTag: 'RBI_TEXT', due: { kind: 'ongoing' } }),
      obligation({ code: 'o2', title: 'Report frauds', sourceTag: { kind: 'AI_UNCHECKED' }, due: { kind: 'event', withinDays: 14, event: 'classification' } }),
    ],
  }), '/documents/md-1?tab=obligations');
  expect(await screen.findByText(/This document is withdrawn/)).toBeInTheDocument();
  const card = screen.getByRole('heading', { name: /Keep records/ }).closest('section')!;
  expect(within(card).getByText("RBI's text, para 12")).toBeInTheDocument();
  expect(within(card).getByText('Ongoing')).toBeInTheDocument();
  const ai = screen.getByRole('heading', { name: /Report frauds/ }).closest('section')!;
  expect(ai).toHaveClass('is-ai-unchecked');
  expect(within(ai).getByText('AI, not checked')).toBeInTheDocument();
  expect(within(ai).getByText('Within 14 days of classification')).toBeInTheDocument();
  expect(within(ai).queryByText(/RBI's text/)).not.toBeInTheDocument();
  expect(screen.queryByText('AI', { selector: '.badge-blue' })).not.toBeInTheDocument();
});

it('lists register changes on the summary', async () => {
  open(detail({ changes: [{ obligationCode: 'o1', obligationTitle: 'Keep records', kind: 'added', effectiveFrom: '2027-04-01', changedAt: '2026-12-01T00:00:00Z' }] }),
       '/documents/md-1?tab=summary');
  expect(await screen.findByRole('heading', { name: /Register changes/ })).toBeInTheDocument();
  expect(screen.getByText('From 1 Apr 2027')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Keep records' })).toHaveAttribute('href', '/documents/md-1?tab=obligations#ob-o1');
});

it('links to the impact note and says when RBI text was read', async () => {
  open(detail({ textReadOn: '2026-12-22' }));
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(screen.getByRole('link', { name: 'Impact note' })).toHaveAttribute('href', '/documents/md-1/impact');
  expect(screen.getByText('RBI text read on 22 Dec 2026.')).toBeInTheDocument();
});

it('says why a document may not apply, with the answers behind it', async () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC' }));
  open(detail({ document: documentSummary({ applies: false, match: 'not_matched', reason: "Not matched by your answers. Check RBI's page if you are unsure.",
    matchReasons: [{ attr: 'layer', question: 'Layer', yourAnswer: 'Base Layer', ruleNeeds: 'Upper Layer', met: false, scope: 'document' }] }) }));
  expect(await screen.findByText('Why it may not apply to you')).toBeInTheDocument();
  expect(screen.getByText('Not matched by your answers: check')).toHaveClass('badge-dashed');
  expect(screen.getByText('Layer: you answered Base Layer. The rule needs Upper Layer.')).toBeInTheDocument();
  expect(screen.queryByText(/doesn't apply/)).not.toBeInTheDocument();
});
