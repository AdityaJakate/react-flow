import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { View } from '../api/types';
import { ProfileProvider } from '../features/profile/profile';
import { LAST_VISIT_KEY } from '../hooks/useLastVisit';
import { documentSummary, obligation } from '../test/fixtures';
import { OverviewPage } from './OverviewPage';

const view = (v: Partial<View> = {}): View => ({
  loaded: true, entityType: 'NBFC', entityTypeName: 'Non-banking financial company (NBFC)', penalties: [],
  documents: [
    documentSummary({ code: 'new-1', title: 'Gold Loan Directions', issuedOn: '2026-12-22', addedAt: '2026-12-26T08:00:00Z', line: 'New rules on gold loans.' }),
    documentSummary({ code: 'draft-1', type: 'Draft', title: 'Draft on co-lending', issuedOn: '2026-12-20', addedAt: '2026-12-26T08:00:00Z',
                      status: 'Draft', statusKind: 'DRAFT', live: false, commentBy: '2027-01-15', deadline: { on: '2027-01-15', what: 'Comments' } }),
    documentSummary({ code: 'other-1', title: 'Bank rules', issuedOn: '2026-12-21', addedAt: '2026-12-26T08:00:00Z', applies: false, match: 'not_matched' }),
    documentSummary({ code: 'old-1', title: 'Old Directions', issuedOn: '2025-06-01', addedAt: '2026-12-26T08:00:00Z',
                      deadline: { on: '2027-02-10', what: 'Board to approve the policy' } }),
  ],
  obligations: [
    obligation({ code: 'o-soon', title: 'File the monthly return', documentCode: 'old-1', documentTitle: 'Old Directions', para: '12',
                 dutyType: 'return', functions: ['cco'], due: { kind: 'recurring', frequency: 'monthly', text: 'Monthly, by the 7th', event: 'by the 7th' } }),
    obligation({ code: 'o-undated', title: 'Keep records', due: { kind: 'undated' } }),
  ],
  events: [{ documentCode: 'new-1', documentTitle: 'Gold Loan Directions', title: 'Takes effect', on: '2027-04-01' }],
  ...v,
});

function Location() { const l = useLocation(); return <p data-testid="where">{l.search}{l.hash}</p>; }

function open(path = '/overview') {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider><MemoryRouter initialEntries={[path]}><OverviewPage /><Location /></MemoryRouter></ProfileProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 11, 26, 12));
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC', layer: 'Middle Layer' }));
  vi.spyOn(api, 'view').mockResolvedValue(view());
  vi.spyOn(api, 'digest').mockResolvedValue({ available: false });
  vi.spyOn(api, 'changes').mockResolvedValue([
    { obligationCode: 'x', obligationTitle: 'X', kind: 'added', changedAt: '2026-12-26T08:00:00Z', documentCode: 'new-1', documentTitle: 'Gold Loan Directions' },
    { obligationCode: 'y', obligationTitle: 'Y', kind: 'added', changedAt: '2026-12-26T08:00:00Z', documentCode: 'new-1', documentTitle: 'Gold Loan Directions' },
  ]);
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); localStorage.clear(); });

it('on a first visit lists what was issued in the last 30 days that applies, and what it did to the register', async () => {
  open();
  const since = await screen.findByRole('region', { name: 'Since your last visit' });
  expect(within(since).getByText('Since 26 Nov 2026 (30 days ago). From now on this browser remembers when you were last here.')).toBeInTheDocument();
  expect(within(since).getAllByRole('link', { name: 'Gold Loan Directions' })[0]).toHaveAttribute('href', '/documents/new-1');
  expect(within(since).getByText('Comments by 15 Jan 2027')).toBeInTheDocument();
  expect(within(since).queryByText('Bank rules')).not.toBeInTheDocument();
  expect(within(since).queryByText('Old Directions')).not.toBeInTheDocument();
  expect(await within(since).findByText('2 added')).toBeInTheDocument();
  expect(within(since).getAllByRole('link', { name: 'Gold Loan Directions' })[1]).toHaveAttribute('href', '/documents/new-1?tab=summary');
  // One request for the whole site, from 30 days ago, for the visitor's profile.
  expect(api.changes).toHaveBeenCalledTimes(1);
  expect(api.changes).toHaveBeenCalledWith(new Date(2026, 10, 26).toISOString(), { entityType: 'NBFC', layer: 'Middle Layer' });
  expect(screen.getByText("What's new and what falls due for an NBFC in the Middle Layer.")).toBeInTheDocument();

  // One more was issued for other types; Show them switches the scope.
  expect(within(since).getByText(/1 more issued for other entity types/)).toBeInTheDocument();
  fireEvent.click(within(since).getByRole('button', { name: 'Show them' }));
  expect(screen.getByTestId('where')).toHaveTextContent('?scope=all');
});

it('on a later visit lists only what was added since', async () => {
  localStorage.setItem(LAST_VISIT_KEY, '2026-12-26T09:00:00.000Z');
  vi.mocked(api.changes).mockResolvedValue([]);
  open();
  const since = await screen.findByRole('region', { name: 'Since your last visit' });
  expect(within(since).getByText('Since 26 Dec 2026, your last visit here.')).toBeInTheDocument();
  expect(within(since).getByText('Nothing new since 26 Dec 2026')).toBeInTheDocument();
  expect(await within(since).findByText("Nothing that applies to you was added, and your register hasn't changed.")).toBeInTheDocument();
  expect(api.changes).toHaveBeenCalledWith('2026-12-26T09:00:00.000Z', { entityType: 'NBFC', layer: 'Middle Layer' });
});

it('lists register changes even when no document is new, such as an editor reclassifying a duty', async () => {
  localStorage.setItem(LAST_VISIT_KEY, '2026-12-26T09:00:00.000Z');
  vi.mocked(api.changes).mockResolvedValue([
    { obligationCode: 'o-soon', obligationTitle: 'File the monthly return', kind: 'changed', changedAt: '2026-12-26T10:00:00Z',
      documentCode: 'old-1', documentTitle: 'Old Directions', fields: { dutyType: { old: 'process', new: 'return' } } },
  ]);
  open();
  const since = await screen.findByRole('region', { name: 'Since your last visit' });
  expect(await within(since).findByText('1 changed')).toBeInTheDocument();
  expect(within(since).getByRole('link', { name: 'Old Directions' })).toHaveAttribute('href', '/documents/old-1?tab=summary');
  expect(within(since).queryByText(/Nothing new since/)).not.toBeInTheDocument();
});

it('makes every stat card a link, and drops drafts and overdue cards', async () => {
  open();
  await screen.findByRole('region', { name: 'Since your last visit' });
  expect(screen.getByRole('link', { name: /New since your last visit/ })).toHaveAttribute('href', '/overview#since');
  const due30 = screen.getByRole('link', { name: /Due in the next 30 days/ });
  expect(due30).toHaveAttribute('href', '/obligations?due=30');
  expect(due30).toHaveTextContent('Next: 7 Jan 2027');
  expect(screen.getByRole('link', { name: /Due in 31 to 90 days/ })).toHaveAttribute('href', '/obligations?due=31-90');
  expect(screen.getByRole('link', { name: /Due in 31 to 90 days/ })).toHaveTextContent('Through 26 Mar 2027');
  expect(screen.getByRole('link', { name: /Takes effect/ })).toHaveAttribute('href', '/overview#takes-effect');
  expect(screen.queryByText(/Drafts open for comment/)).not.toBeInTheDocument();
  expect(screen.queryByText(/Overdue/)).not.toBeInTheDocument();
});

it('lists dues in two windows, with the exact next date of a repeating duty and documents\' deadlines', async () => {
  open();
  const soon = await screen.findByRole('region', { name: /Due in the next 30 days/ });
  expect(within(soon).getByRole('link', { name: 'File the monthly return' })).toHaveAttribute('href', '/documents/old-1?tab=obligations#ob-o-soon');
  expect(within(soon).getByText('Every month, by the 7th')).toBeInTheDocument();
  expect(within(soon).getByText('Due soon')).toHaveClass('sr-only');
  expect(within(soon).getByText('Return')).toBeInTheDocument();
  // The draft's comment date is not a duty.
  expect(within(soon).queryByText('Comments')).not.toBeInTheDocument();
  const later = screen.getByRole('region', { name: /Due in 31 to 90 days/ });
  expect(within(later).getByRole('link', { name: 'Board to approve the policy' })).toBeInTheDocument();
  expect(within(later).queryByText('Due soon')).not.toBeInTheDocument();
  expect(within(later).getByText(/Duties with no fixed date/)).toBeInTheDocument();
});

it('keeps takes-effect dates apart from dues', async () => {
  open();
  const te = await screen.findByRole('region', { name: /Takes effect/ });
  expect(within(te).getByText(/Takes effect 1 Apr 2027/)).toBeInTheDocument();
  expect(within(te).getByText('The rules in it start on this date. Not a duty by itself.')).toBeInTheDocument();
});

it('shows 30 days of changes by default, drafts with their comment date', async () => {
  open();
  const changed = await screen.findByRole('region', { name: /What changed/ });
  expect(within(changed).getByRole('radio', { name: '30 days' })).toHaveAttribute('aria-checked', 'true');
  expect(within(changed).getByText('Comments by 15 Jan 2027')).toBeInTheDocument();
  expect(within(changed).queryByText('Old Directions')).not.toBeInTheDocument();
  fireEvent.click(within(changed).getByRole('radio', { name: 'All' }));
  expect(within(changed).getByRole('link', { name: 'Old Directions' })).toBeInTheDocument();
});

it('with All in the address asks for the whole register and keeps All in its links', async () => {
  open('/overview?scope=all');
  await screen.findByRole('region', { name: 'Since your last visit' });
  expect(api.view).toHaveBeenCalledWith(undefined);
  expect(api.changes).toHaveBeenCalledWith(expect.any(String), undefined);
  expect(screen.getByText('Everything RBI has issued that is loaded here, for every entity type.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Due in the next 30 days/ })).toHaveAttribute('href', '/obligations?due=30&scope=all');
  expect(screen.getByRole('link', { name: 'Bank rules' })).toHaveAttribute('href', '/documents/other-1?scope=all');
});

it('ends with the weekly email card where mail is set up', async () => {
  vi.mocked(api.digest).mockResolvedValue({ available: true });
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [] });
  open();
  const card = await screen.findByRole('region', { name: 'Weekly email' });
  expect(card).toHaveAttribute('id', 'weekly-email');
  expect(within(card).getByText(/We keep only your email address and your answers \(NBFC, Middle Layer\)/)).toBeInTheDocument();
});

const follow = (items: object[]) => localStorage.setItem('rbi.following', JSON.stringify(items));

it("shows nothing about following until something is followed", async () => {
  open();
  await screen.findByRole('region', { name: 'Since your last visit' });
  expect(screen.queryByRole('region', { name: /You follow/ })).not.toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /Following \(/ })).not.toBeInTheDocument();
});

it('lists what changed for followed documents and themes since the last visit, with a way to manage them', async () => {
  localStorage.setItem(LAST_VISIT_KEY, '2026-12-15T00:00:00Z');
  follow([
    { kind: 'doc', value: 'new-1', label: 'Gold Loan Directions', since: '2026-12-01T00:00:00Z' },
    { kind: 'dutyType', value: 'return', label: 'Return duties', since: '2026-12-01T00:00:00Z' },
    { kind: 'term', value: 'nothing here', label: '"nothing here"', since: '2026-12-01T00:00:00Z' },
  ]);
  vi.mocked(api.changes).mockResolvedValue([
    { obligationCode: 'x', obligationTitle: 'Value the gold', kind: 'added', changedAt: '2026-12-26T08:00:00Z', documentCode: 'new-1', documentTitle: 'Gold Loan Directions' },
    { obligationCode: 'o-soon', obligationTitle: 'File the monthly return', kind: 'changed', changedAt: '2026-12-22T08:00:00Z', documentCode: 'old-1', documentTitle: 'Old Directions' },
  ]);
  open();
  const card = await screen.findByRole('region', { name: /You follow/ });
  expect(await within(card).findByText('4 changes for 2 things you follow since 15 Dec 2026.')).toBeInTheDocument();
  expect(within(card).getByRole('link', { name: 'Manage what you follow' })).toHaveAttribute('href', '/following');
  expect(within(card).getByRole('heading', { name: 'Gold Loan Directions' })).toBeInTheDocument();
  expect(within(card).getByRole('link', { name: 'Value the gold' })).toHaveAttribute('href', '/documents/new-1?tab=obligations#ob-x');
  expect(within(card).getByText(/Amended 22 Dec 2026:/)).toBeInTheDocument();
  expect(within(card).getAllByText('Matched on: duty type Return')).toHaveLength(2);
  expect(within(card).queryByRole('heading', { name: '"nothing here"' })).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Following (3)' })).toHaveAttribute('href', '/following');
  expect(api.changes).toHaveBeenCalledWith(expect.any(String));
});

it('says when nothing is new for what is followed', async () => {
  localStorage.setItem(LAST_VISIT_KEY, '2026-12-15T00:00:00Z');
  follow([{ kind: 'term', value: 'nothing here', label: '"nothing here"', since: '2026-12-01T00:00:00Z' }]);
  open();
  const card = await screen.findByRole('region', { name: /You follow/ });
  expect(await within(card).findByText('Nothing new for what you follow since 15 Dec 2026.')).toBeInTheDocument();
});

it('lists what changed with the title as the only link, and no RBI button', async () => {
  open();
  const section = await screen.findByRole('region', { name: /What changed/ });
  expect(within(section).queryByRole('link', { name: /RBI/ })).not.toBeInTheDocument();
  for (const item of within(section).getAllByRole('listitem')) expect(within(item).getAllByRole('link')).toHaveLength(1);
});
