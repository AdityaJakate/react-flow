import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import type { AsOn, DocumentDetail, LinkedFaq } from '../api/types';
import { FOLLOWING_KEY } from '../features/following/following';
import { documentSummary } from '../test/fixtures';
import { renderPage } from '../test/render';
import { ReaderPage } from './ReaderPage';

vi.mock('../features/activity/activity', () => ({ countClick: vi.fn() }));

const NOTE = 'Worked out from the dates we hold; it is not a record of what this site showed on that date.';
const amendment = { relation: 'Changed by', direction: 'in' as const, code: 'rbcA2', type: 'Amendment', title: 'RBC Amendment 2', issuedOn: '2026-11-01',
  status: 'In force from 1 Jan 2027', statusKind: 'IN_FORCE_FROM' as const, effectiveOn: '2027-01-01' };
const asOn = (a: Partial<AsOn> = {}): AsOn => ({ date: '2026-12-26', isToday: true, note: NOTE, amendmentsInForce: [], amendmentsNotYet: [amendment], ...a });

/** The document as the server works it out for `date` (today when none). */
function detail(date?: string): DocumentDetail {
  const dated = !!date;
  return {
    document: documentSummary({ code: 'rbc', title: 'Capital Directions', shortTitle: 'Capital Directions', sourceUrl: 'https://www.rbi.org.in/x' }),
    summary: [], todos: [], versions: [], obligations: [], penalties: [], changes: [], links: [amendment],
    chapters: [{ code: 'c1', name: 'Chapter I', paragraphs: [
      { no: '1', text: 'In force text', inForceFrom: '2025-11-28', inForceOnDate: true },
      { no: '101A', text: 'Inserted text', inForceFrom: '2027-01-01', inForceOnDate: false,
        notices: [{ documentCode: 'rbcA2', title: 'RBC Amendment 2', effectiveOn: '2027-01-01', statusKind: 'IN_FORCE_FROM', kind: 'Inserted', inForceOnDate: false }] },
    ] }],
    asOn: dated ? asOn({ date, isToday: false }) : asOn(),
  };
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 11, 26, 12));
  vi.spyOn(api, 'document').mockImplementation(async (_code, _p, date) => detail(date));
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); localStorage.clear(); });

const open = (path = '/documents/rbc') => renderPage(<ReaderPage />, { path, route: '/documents/:code' });

it('shows today without a banner, and offers the quick dates', async () => {
  open();
  await screen.findByRole('heading', { name: 'Capital Directions' });
  expect(screen.queryByRole('region', { name: 'Date shown' })).not.toBeInTheDocument();
  const quick = screen.getByRole('group', { name: 'Quick dates' });
  expect(within(quick).getAllByRole('button').map((b) => b.textContent)).toEqual(['Today', '31 Mar 2025', '31 Mar 2026', '1 Jan 2027 (next change)']);
  expect(screen.getByText('Inserted text').closest('article')).not.toHaveClass('is-not-yet');
});

it('works the document out as on a picked date, keeping it in the address with the tab', async () => {
  open('/documents/rbc?tab=full');
  fireEvent.click(await screen.findByRole('button', { name: '31 Mar 2026' }));
  const banner = await screen.findByRole('region', { name: 'Date shown' });
  expect(within(banner).getByText('Showing the position as on 31 Mar 2026')).toBeInTheDocument();
  expect(within(banner).getByText(NOTE)).toBeInTheDocument();
  expect(api.document).toHaveBeenLastCalledWith('rbc', undefined, '2026-03-31');
  expect(screen.getByTestId('location')).toHaveTextContent('/documents/rbc?tab=full&asOn=2026-03-31');
  expect(screen.getByTestId('live-region')).toHaveTextContent('Showing the position as on 31 Mar 2026.');

  const inserted = screen.getByText('Inserted text').closest('article')!;
  expect(inserted).toHaveClass('is-not-yet');
  expect(within(inserted).getByText('Not yet in force on 31 Mar 2026 (from 1 Jan 2027)')).toBeInTheDocument();
  expect(within(inserted).getByText(/Will be inserted on 1 Jan 2027, by/).textContent).toBe('Will be inserted on 1 Jan 2027, by RBC Amendment 2 · not yet in force on that date.');
  expect(screen.getByText('In force text').closest('article')).not.toHaveClass('is-not-yet');

  const amendments = screen.getByRole('region', { name: 'Amendments' });
  expect(within(amendments).getByRole('heading', { name: 'Not yet in force on 31 Mar 2026 (1)' })).toBeInTheDocument();
  expect(within(amendments).getByRole('link', { name: 'RBC Amendment 2' })).toHaveAttribute('href', '/documents/rbcA2');
});

it("says the Obligations tab shows today's position, and goes back to today", async () => {
  open('/documents/rbc?tab=obligations&asOn=2026-03-31');
  expect(await screen.findByText("This tab shows today's position.")).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Back to today' }));
  expect(await screen.findByTestId('location')).toHaveTextContent(/^\/documents\/rbc\?tab=obligations$/);
  await waitFor(() => expect(screen.queryByText("This tab shows today's position.")).not.toBeInTheDocument());
});

it('offers the way back to today when a date fails to load', async () => {
  vi.mocked(api.document).mockRejectedValue(new ApiError(400, 'asOn must be a date such as 2026-03-31.'));
  open('/documents/rbc?asOn=2026-03-31');
  expect(await screen.findByRole('alert')).toHaveTextContent('asOn must be a date such as 2026-03-31.');
  expect(screen.getByRole('button', { name: 'Back to today' })).toBeInTheDocument();
});

it('ignores a date in the address that is not a real day', async () => {
  open('/documents/rbc?asOn=2026-02-30');
  await screen.findByRole('heading', { name: 'Capital Directions' });
  expect(api.document).toHaveBeenCalledWith('rbc', undefined, undefined);
});

it('follows the document from its header', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Follow' }));
  expect(JSON.parse(localStorage.getItem(FOLLOWING_KEY)!)[0]).toMatchObject({ kind: 'doc', value: 'rbc', label: 'Capital Directions' });
  expect(screen.getByRole('button', { name: 'Following' })).toHaveAttribute('aria-pressed', 'true');
});

const faq = (id: number, kind: LinkedFaq['link']['kind']): LinkedFaq => ({
  id, question: `Question ${id}?`, answer: `Answer ${id}.`,
  faq: { externalId: '179', title: 'ARCs', url: 'https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179', readOn: '2026-12-26' },
  link: { kind, label: kind === 'rbi_cites' ? 'RBI text' : 'Our mapping', matchedOn: `Matched ${id}` },
});

it("shows RBI's FAQs under the paragraph they cite and for the whole document", async () => {
  vi.mocked(api.document).mockImplementation(async () => ({ ...detail(), faqs: { byParagraph: { '1': [faq(1, 'rbi_cites')] }, document: [faq(2, 'our_mapping')] } }));
  open();
  const para = (await screen.findByText('In force text')).closest('article')!;
  fireEvent.click(within(para).getByRole('button', { name: 'RBI FAQ: Question 1?' }));
  expect(within(para).getByText('Answer 1.')).toBeVisible();
  expect(within(screen.getByRole('region', { name: 'RBI FAQs on this document' })).getByRole('button', { name: 'RBI FAQ: Question 2?' })).toBeInTheDocument();
});

it('shows notes on the sections the Directions are made under as what the text says, apart from penalties', async () => {
  vi.mocked(api.document).mockImplementation(async () => ({ ...detail(), aiModel: 'claude', penaltyNotes: [
    { text: 'Issued under Section 35A of the BR Act.', paras: ['1'], kind: 'direction_power' },
    { text: 'Breaches attract penalties.', paras: ['2'], kind: 'consequence' },
  ] }));
  open('/documents/rbc?tab=penalties');
  const says = await screen.findByRole('region', { name: /^What the text says AI/ });
  expect(within(says).getByText(/Issued under Section 35A/)).toBeInTheDocument();
  expect(within(says).getByText('The sections these Directions are made under. They are not the section RBI fines under.')).toBeInTheDocument();
  const breaches = screen.getByRole('region', { name: /about non-compliance/ });
  expect(within(breaches).getByText(/Breaches attract penalties/)).toBeInTheDocument();
  expect(within(breaches).queryByText(/Section 35A/)).not.toBeInTheDocument();
});

it('keeps the old text, marked busy, while another date is worked out', async () => {
  vi.mocked(api.document).mockImplementation((_c, _p, date) => (date ? new Promise(() => {}) : Promise.resolve(detail())));
  open();
  fireEvent.click(await screen.findByRole('button', { name: '31 Mar 2025' }));
  expect(await screen.findByText('Working out the position as on 31 Mar 2025…')).toBeInTheDocument();
  expect(screen.getByRole('tabpanel')).toHaveAttribute('aria-busy', 'true');
  expect(screen.getByText('In force text')).toBeInTheDocument();
});
