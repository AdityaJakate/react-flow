import { StrictMode } from 'react';
import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import type { DocumentDetail, Paragraph } from '../api/types';
import { documentSummary, obligation } from '../test/fixtures';
import { renderPage } from '../test/render';
import { ReaderPage } from './ReaderPage';

vi.mock('../features/activity/activity', () => ({ countClick: vi.fn() }));

const NOTE = 'Worked out from the dates we hold; it is not a record of what this site showed on that date.';
// As GET /api/documents/{code}/terms sends it: the address in reader form.
const BOARD = { term: 'Board', address: 'Ch I, 3(1)(iv)', text: '(iv) "Board" means the Board of Directors.' };

function detail(paragraphs: Paragraph[], d: Partial<DocumentDetail> = {}, date?: string): DocumentDetail {
  return {
    document: documentSummary({ code: 'frm', title: 'Fraud Directions', shortTitle: 'Fraud Directions' }),
    summary: [], todos: [], versions: [], obligations: [], penalties: [], changes: [], links: [],
    chapters: [{ code: 'c2', name: 'Chapter II', paragraphs }],
    asOn: { date: date ?? '2026-12-26', isToday: !date, note: NOTE, amendmentsInForce: [], amendmentsNotYet: [], ...(date ? { textAsOn: true, changedSince: 4, deletedSince: 1, insertedSince: 2, textFrom: '2023-01-01' } : {}) },
    ...d,
  };
}

const AMENDED = { madeBy: 'amendment', amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment', validFrom: '2026-06-01', versions: 2 };

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 11, 26, 12));
  vi.spyOn(api, 'terms').mockResolvedValue([BOARD]);
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); localStorage.clear(); });

const open = (path = '/documents/frm') => renderPage(<ReaderPage />, { path, route: '/documents/:code' });

it('marks paragraphs changed or deleted after the date shown, linking the amendment', async () => {
  vi.spyOn(api, 'document').mockImplementation(async (_c, _p, date) => detail([
    { no: '5.2', text: 'Report within fifteen days.', address: 'c2/5.2', version: { madeBy: 'import', validFrom: '2023-01-01', validTo: '2026-06-01' },
      changedSince: { on: '2026-06-01', kind: 'changed', by: 'amendment', amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment' } },
    { no: '9', text: 'A paragraph RBI deleted later.', address: 'c2/9', deletedOn: '2026-06-01',
      changedSince: { on: '2026-06-01', kind: 'deleted', by: 'amendment', amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment' } },
    { no: '10', text: 'A paragraph read again later.', changedSince: { on: '2026-09-01', kind: 'changed', by: 'import' } },
  ], {}, date));
  open('/documents/frm?asOn=2026-03-31');
  const changed = (await screen.findByText('Report within fifteen days.')).closest('article')!;
  expect(changed).toHaveTextContent('Changed on 1 Jun 2026 by Second amendment.');
  expect(within(changed).getByRole('link', { name: 'Second amendment' })).toHaveAttribute('href', '/documents/nt-14010');
  const deleted = screen.getByText('A paragraph RBI deleted later.').closest('article')!;
  expect(deleted).toHaveClass('is-deleted');
  expect(deleted).toHaveTextContent('Deleted on 1 Jun 2026 by Second amendment. Shown struck, as it stood on that date.');
  expect(screen.getByText('A paragraph read again later.').closest('article')).toHaveTextContent("Changed on 1 Sep 2026 by a later reading of RBI's page.");
  const banner = screen.getByRole('region', { name: 'Date shown' });
  expect(banner).toHaveTextContent("RBI's text below is as it stood on 31 Mar 2026. Since then 4 paragraphs changed, 1 was deleted and 2 were added (not shown, as they weren't there yet).");
});

it('shows current text on today\'s view, saying which amendment wrote a paragraph, and no change marks', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([{ no: '5.2', text: 'Report within seven days.', version: AMENDED }]));
  open();
  const p = (await screen.findByText('Report within seven days.')).closest('article')!;
  expect(p).toHaveTextContent('As amended by Second amendment from 1 Jun 2026.');
  expect(p).not.toHaveTextContent('Changed on');
  expect(p).not.toHaveClass('is-deleted');
});

it('says when the date is before the first text held', async () => {
  vi.spyOn(api, 'document').mockImplementation(async (_c, _p, date) => detail([], {}, date));
  open('/documents/frm?asOn=2020-03-31');
  expect(await screen.findByText('We hold RBI\'s text from 1 Jan 2023.')).toBeInTheDocument();
});

it('makes defined terms in the full text buttons that open their definition, once per paragraph', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([{ no: '4', text: 'The Board shall approve it.\n\nThe Board shall review it yearly.' }]));
  open();
  const buttons = await screen.findAllByRole('button', { name: "Board: show RBI's definition" });
  expect(buttons).toHaveLength(1);
  fireEvent.click(buttons[0]);
  expect(screen.getByRole('group', { name: 'Definition of Board' })).toHaveTextContent("RBI's definition, Ch I, 3(1)(iv)");
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.queryByRole('group', { name: 'Definition of Board' })).not.toBeInTheDocument();
  expect(buttons[0]).toHaveFocus();
});

it('marks terms in StrictMode too, and only as RBI spells a one-word term', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([
    { no: '4', text: 'The Boards shall approve it.\n\nThe Board shall review it yearly.' },
    { no: '5', text: 'Each board of trade shall be told.' },
  ]));
  renderPage(<StrictMode><ReaderPage /></StrictMode>, { path: '/documents/frm', route: '/documents/:code' });
  const buttons = await screen.findAllByRole('button', { name: /show RBI's definition/ });
  expect(buttons.map((b) => b.textContent)).toEqual(['Boards']);
  expect(screen.getByText(/Each board of trade/).closest('article')).not.toContainElement(buttons[0]);
});

it('shows plain text when the server has no terms endpoint', async () => {
  vi.mocked(api.terms).mockRejectedValue(new ApiError(404, 'Not found'));
  vi.spyOn(api, 'document').mockResolvedValue(detail([{ no: '4', text: 'The Board shall approve it.' }]));
  open();
  expect(await screen.findByText('The Board shall approve it.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /show RBI's definition/ })).not.toBeInTheDocument();
});

it('shows the duty card\'s clause address, its carve-out notice, terms in its quote and where retired duties went', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([], {
    obligations: [obligation({ code: 'd1', documentCode: 'frm', title: 'Board approves the fraud policy', address: 'Ch II, 4(1)(a)', para: 'II/4',
      quote: 'The Board shall approve the policy.', quoteTag: 'RBI_TEXT', terms: [BOARD],
      carveOut: { address: 'Para 4 proviso', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: false, line: 'Who it covers may be narrower: see para 4 proviso' } })],
    retiredObligations: [obligation({ code: 'd0', documentCode: 'frm', title: 'Report within fifteen days', para: '5.2', live: false, retiredAt: '2026-06-01T00:00:00Z',
      successor: { kind: 'changed_in', code: 'd5', title: 'Report within seven days', documentCode: 'frm' } })],
  }));
  open('/documents/frm?tab=obligations');
  const card = (await screen.findByRole('heading', { name: 'Board approves the fraud policy' })).closest('section')!;
  expect(card).toHaveTextContent('Ch II, 4(1)(a)');
  expect(card).toHaveTextContent("RBI's text, Ch II, 4(1)(a)");
  expect(within(card).getByRole('note')).toHaveTextContent('Who it covers may be narrower: see para 4 proviso');
  expect(within(card).getByRole('button', { name: "Board: show RBI's definition" })).toBeInTheDocument();
  const retired = screen.getByRole('list', { name: 'Duties that no longer apply' });
  expect(retired).toHaveTextContent('Report within fifteen daysPara 5.2No longer applies from 1 Jun 2026Changed in d5 (Report within seven days)');
  expect(within(retired).getByRole('link', { name: 'd5' })).toHaveAttribute('href', '/documents/frm?tab=obligations#ob-d5');
});

it('shows a withdrawn document\'s duty with where it went', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([], {
    obligations: [obligation({ code: 'd1', documentCode: 'frm', title: 'Keep fraud records', live: false, successor: { kind: 'dropped_by_rbi', on: '2026-04-01' } })],
  }));
  open('/documents/frm?tab=obligations');
  const card = (await screen.findByRole('heading', { name: 'Keep fraud records' })).closest('section')!;
  expect(card).toHaveTextContent('Dropped by RBI on 1 Apr 2026');
});

it('lists every version of a changed paragraph on request, oldest first', async () => {
  vi.spyOn(api, 'document').mockResolvedValue(detail([{ no: '5.2', text: 'Report within seven days.', address: 'c2/5.2', version: AMENDED }]));
  vi.spyOn(api, 'paragraphHistory').mockResolvedValue({ document: 'frm', address: 'c2/5.2', no: '5.2', versions: [
    { validFrom: '2023-01-01', validTo: '2026-06-01', madeBy: 'import', text: 'Report within fifteen days.' },
    { validFrom: '2026-06-01', validTo: null, madeBy: 'amendment', amendmentCode: 'nt-14010', amendmentTitle: 'Second amendment', text: 'Report within seven days.' },
  ] });
  open();
  const toggle = await screen.findByRole('button', { name: 'All 2 versions of this paragraph' });
  expect(api.paragraphHistory).not.toHaveBeenCalled();
  fireEvent.click(toggle);
  expect(toggle).toHaveAttribute('aria-expanded', 'true');
  const list = await screen.findByRole('list', { name: 'Versions of this paragraph, oldest first' });
  expect(api.paragraphHistory).toHaveBeenCalledWith('frm', 'c2/5.2');
  expect(within(list).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    "From 1 Jan 2023 to 1 Jun 2026Read from RBI's pageReport within fifteen days.",
    'From 1 Jun 2026, currentWritten by applying Second amendmentReport within seven days.',
  ]);
});
