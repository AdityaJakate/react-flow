import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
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
afterEach(() => { vi.restoreAllMocks(); Object.assign(navigator, { clipboard: undefined }); });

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
  expect(within(ai).getByText('AI draft · not checked')).toBeInTheDocument();
  expect(within(ai).getByText('Within 14 days of classification')).toBeInTheDocument();
  expect(within(ai).queryByText(/RBI's text, para/)).not.toBeInTheDocument();
  // Every duty card ends with the reading-aid line.
  expect(within(card).getByText("RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
  expect(within(ai).getByText("RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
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

const chapters = (): DocumentDetail['chapters'] => [
  { code: 'c1', name: 'Chapter I', paragraphs: [{ no: '1', text: 'First text' }] },
  { code: 'c2', name: 'Chapter II', paragraphs: [{ no: '11A', heading: 'Gold loans', text: 'Loan to value',
    notices: [{ documentCode: 'amd-1', title: 'Gold Loan Amendment', effectiveOn: '2099-04-01', statusKind: 'IN_FORCE_FROM', kind: 'Changed' }] }] },
  { code: 'c3', name: 'Chapter III', paragraphs: [{ no: '42', text: 'Closed text' }] },
];

it('opens the first chapter and the changed ones, with contents that mark changes', async () => {
  open(detail({ chapters: chapters() }));
  await screen.findByText('First text');
  expect(screen.getByText('Loan to value')).toBeInTheDocument();
  expect(screen.queryByText('Closed text')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: /Chapter III/ })).toHaveAttribute('aria-expanded', 'false');
  const nav = screen.getAllByRole('navigation', { name: 'Contents' })[0];
  expect(within(nav).getByRole('link', { name: 'Chapter II (has changes)' })).toBeInTheDocument();
  expect(within(nav).getByRole('link', { name: 'Chapter I' })).toBeInTheDocument();

  fireEvent.click(within(nav).getByRole('link', { name: 'Chapter III' }));
  expect(screen.getByText('Closed text')).toBeInTheDocument();
  expect(document.getElementById('chapter-c3')).toHaveFocus();

  fireEvent.click(screen.getByRole('button', { name: 'Close all' }));
  expect(screen.queryByText('First text')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Open all' }));
  expect(screen.getByText('Closed text')).toBeInTheDocument();
});

it('opens the right chapters when moving between documents it already has', async () => {
  const a = detail({ document: documentSummary({ code: 'md-1', title: 'Doc A' }), chapters: [
    { code: 'a1', name: 'A one', paragraphs: [{ no: '1', text: 'A first', notices: [{ documentCode: 'amd-1', title: 'To B', statusKind: 'IN_FORCE', kind: 'Changed' }] }] },
  ] });
  const b = detail({ document: documentSummary({ code: 'amd-1', title: 'Doc B' }), chapters: [
    { code: 'b1', name: 'B one', paragraphs: [{ no: '1', text: 'B first', notices: [{ documentCode: 'md-1', title: 'Back to A', statusKind: 'IN_FORCE', kind: 'Changed' }] }] },
  ] });
  open(a);
  vi.mocked(api.document).mockImplementation(async (code) => (code === 'amd-1' ? b : a));
  fireEvent.click(await screen.findByRole('link', { name: 'To B' }));
  fireEvent.click(await screen.findByRole('link', { name: 'Back to A' }));
  // Doc A comes from the cache straight away, with its own first chapter open.
  expect(screen.getByText('A first')).toBeInTheDocument();
});

it('lands on the paragraph a link names: opens its chapter, focuses and marks it', async () => {
  open(detail({ chapters: chapters() }), '/documents/md-1?tab=full#para-42');
  const para = await screen.findByRole('article', { name: 'Paragraph 42' });
  expect(para).toHaveFocus();
  expect(para).toHaveClass('is-target');
  fireEvent.blur(para, { relatedTarget: document.body });
  expect(para).not.toHaveClass('is-target');
});

it('says when the paragraph a link names is not in the stored text', async () => {
  open(detail({ chapters: chapters() }), '/documents/md-1?tab=full#para-99');
  expect(await screen.findByText(/Paragraph 99 isn't in the stored text/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: "Read it on RBI's website." })).toHaveAttribute('href', 'https://www.rbi.org.in/x');
});

it('gives each paragraph a link of its own, with a button that copies it', async () => {
  const writeText = vi.fn().mockResolvedValue(undefined);
  Object.assign(navigator, { clipboard: { writeText } });
  open(detail({ chapters: chapters() }));
  await screen.findByText('Loan to value');
  expect(screen.getByRole('link', { name: '11A' })).toHaveAttribute('href', '/documents/md-1#para-11A');
  fireEvent.click(screen.getByRole('button', { name: 'Copy link to paragraph 11A' }));
  expect(await screen.findByRole('button', { name: 'Link copied to paragraph 11A' })).toHaveTextContent('Link copied');
  expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/documents/md-1?tab=full#para-11A`);
  expect(screen.getByText('Link copied to paragraph 11A', { selector: '[aria-live]' })).toBeInTheDocument();
});

it('says what changes a paragraph, linking to the changing document', async () => {
  open(detail({ chapters: chapters() }));
  const notice = await screen.findByText(/Will change on 1 Apr 2099, by/);
  expect(notice).toHaveTextContent('Will change on 1 Apr 2099, by Gold Loan Amendment.');
  expect(within(notice).getByRole('link', { name: 'Gold Loan Amendment' })).toHaveAttribute('href', '/documents/amd-1');
});

it('shows more than three notices on request', async () => {
  const n = (i: number) => ({ documentCode: `a${i}`, title: `Amendment ${i}`, effectiveOn: '2026-01-0' + i, statusKind: 'IN_FORCE' as const, kind: 'Changed' as const });
  open(detail({ chapters: [{ code: 'c1', name: 'Chapter I', paragraphs: [{ no: '1', notices: [n(1), n(2), n(3), n(4), n(5)] }] }] }));
  await screen.findByText('Amendment 1');
  expect(screen.queryByText('Amendment 4')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: '2 more changes' }));
  expect(screen.getByText('Amendment 5')).toBeInTheDocument();
});

it('hides the Compare tab without a comparison, and falls back to the full text', async () => {
  open(detail(), '/documents/md-1?tab=compare');
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(screen.queryByRole('tab', { name: /Compare/ })).not.toBeInTheDocument();
  expect(screen.getByRole('tab', { name: /Full document/ })).toHaveAttribute('aria-selected', 'true');
});

it('groups linked documents, with the title as the one link', async () => {
  open(detail({ links: [
    { relation: 'Changes', direction: 'out', code: 'md-9', type: 'Master Direction', title: 'Older Directions', issuedOn: '2020-01-01', status: 'Amended', statusKind: 'AMENDED' },
    { relation: 'Repealed by', direction: 'in', code: 'n-2', type: 'Notification', title: 'Repealing Notice', issuedOn: '2026-12-01', status: 'In force', statusKind: 'IN_FORCE' },
  ] }), '/documents/md-1?tab=linked');
  const changes = (await screen.findByRole('heading', { name: 'What this document changes' })).closest('section')!;
  expect(within(changes).getByRole('link', { name: 'Older Directions' })).toHaveAttribute('href', '/documents/md-9');
  expect(within(changes).getByText('Issued 1 Jan 2020')).toBeInTheDocument();
  expect(within(changes).queryByRole('link', { name: 'View' })).not.toBeInTheDocument();
  const changedBy = screen.getByRole('heading', { name: 'What changes this document' }).closest('section')!;
  expect(within(changedBy).getByText('Repealed by')).toBeInTheDocument();
  expect(screen.queryByRole('radiogroup', { name: 'View' })).not.toBeInTheDocument();
});

it('shows duty type, who and penalised theme on obligation cards, and no priority', async () => {
  open(detail({ obligations: [obligation({ code: 'o1', title: 'File the return', dutyType: 'return', functions: ['cco'], classifiedBy: 'editor', penalisedTheme: true })] }),
       '/documents/md-1?tab=obligations');
  const card = (await screen.findByRole('heading', { name: 'File the return' })).closest('section')!;
  expect(within(card).getByText('Return')).toBeInTheDocument();
  expect(within(card).getByText('Set by an editor')).toBeInTheDocument();
  expect(within(card).getByText('Chief Compliance Officer')).toBeInTheDocument();
  expect(within(card).getByText(/RBI has penalised this theme/)).toBeInTheDocument();
  expect(within(card).queryByText('Medium')).not.toBeInTheDocument();
});

it('names the tab after the document', async () => {
  open(detail({ document: documentSummary({ shortTitle: 'KYC MD' }) }));
  await screen.findByRole('heading', { name: 'KYC Directions' });
  expect(document.title).toBe('KYC MD · RBI Simplify');
});

it('says who each duty covers and lets a reader report an error on it', async () => {
  open(detail({ obligations: [
    obligation({ code: 'e', title: 'Editor duty', applicabilityFrom: 'editor' }),
    obligation({ code: 'i', title: 'Inherited duty', applicabilityFrom: 'inherited' }),
  ] }), '/documents/md-1?tab=obligations');
  const editor = (await screen.findByRole('heading', { name: 'Editor duty' })).closest('section')!;
  expect(within(editor).getByText('Who it covers: set by an editor')).toBeInTheDocument();
  const inherited = screen.getByRole('heading', { name: 'Inherited duty' }).closest('section')!;
  expect(within(inherited).getByText('Who it covers: inherited from the document')).toBeInTheDocument();
  fireEvent.click(within(inherited).getByRole('button', { name: 'Looks wrong' }));
  expect(within(inherited).getByText('About: Inherited duty')).toBeInTheDocument();
  expect(within(inherited).getByRole('radio', { name: 'The date or deadline' })).toHaveFocus();
});

it('shows a duty that passed the automatic checks with its clause address', async () => {
  open(detail({
    obligations: [obligation({ code: 'o3', title: 'Report frauds', para: '2', address: 'Ch IV, 2(1)(b)', source: 'ai', sourceTag: { kind: 'AUTO_CHECKED' },
      quote: 'Every NBFC shall report frauds.', quoteTag: 'RBI_TEXT' })],
  }), '/documents/md-1?tab=obligations');
  const card = (await screen.findByRole('heading', { name: /Report frauds/ })).closest('section')!;
  expect(within(card).getByText('Passed automatic checks · not read by a person')).toHaveClass('badge-green');
  expect(within(card).getByText('Ch IV, 2(1)(b)')).toBeInTheDocument();
  expect(within(card).queryByText('Para 2')).not.toBeInTheDocument();
  // RBI's sentence names the chapter too, as paragraph numbers can repeat across chapters.
  expect(within(card).getByRole('heading', { name: "RBI's text, Ch IV, 2(1)(b) RBI text" })).toBeInTheDocument();
  // Not an AI draft: it isn't hidden or marked as one.
  expect(card).not.toHaveClass('is-ai-unchecked');
});

it("shows the duty card's Who, By when, condition and three dates, with Looks wrong at its foot", async () => {
  open(detail({ obligations: [obligation({
    code: 'd', title: 'Report a fraud', bearer: 'entity', functions: ['board'], issuedOn: '2024-07-15', inForceFrom: '2024-07-15', firstDueOn: '2030-01-14',
    quote: 'shall report within 14 days, provided that the Board is told of large ones.', quoteTag: 'RBI_TEXT',
  })] }), '/documents/md-1?tab=obligations');
  const card = (await screen.findByRole('heading', { name: 'Report a fraud' })).closest('section')!;
  expect(within(card).getByText('The entity: Board')).toBeInTheDocument();
  expect(within(card).getByText('By when')).toBeInTheDocument();
  expect(within(card).getByText('provided that the Board is told of large ones')).toBeInTheDocument();
  expect(within(within(card).getByRole('list', { name: 'Dates' })).getAllByRole('listitem').map((li) => li.textContent))
    .toEqual(['Issued 15 Jul 2024', 'In force from 15 Jul 2024', 'First due 14 Jan 2030']);
  const foot = card.querySelector('.duty-card-foot')!;
  expect(foot).toHaveTextContent("RBI's text prevails. Reading aid, not legal advice.");
  expect(within(foot as HTMLElement).getByRole('button', { name: 'Looks wrong' })).toBeInTheDocument();
});

it("falls back to the document's issue date for an older server's duty", async () => {
  open(detail({ obligations: [obligation({ code: 'old', title: 'Old duty' })] }), '/documents/md-1?tab=obligations');
  const card = (await screen.findByRole('heading', { name: 'Old duty' })).closest('section')!;
  expect(within(card).getByRole('list', { name: 'Dates' })).toHaveTextContent(/^Issued /);
});
