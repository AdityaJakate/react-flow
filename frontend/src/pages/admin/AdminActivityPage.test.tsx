import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import { adminApi, type ActivityReport, type EntityTypeActivity } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminActivityPage } from './AdminActivityPage';

const REPORT: ActivityReport = {
  documents: [
    { documentCode: 'md-1', title: 'KYC Directions', type: 'Master Direction', people: 100, opens: 140, rbiClicks: 25 },
    { documentCode: 'md-2', title: 'Governance Directions', type: 'Master Direction', people: 1, opens: 1, rbiClicks: 0 },
  ],
  tabs: [{ tab: 'summary', clicks: 12 }, { tab: 'linked', clicks: 3 }],
};

const BY_TYPE: EntityTypeActivity = {
  periods: [1, 7, 30, 90, 0],
  rows: [
    { entityType: null, name: 'Not picked yet', people: [20, 300, 1100, 3000, 9800], opens: [25, 410, 1500, 4000, 12000], rbiClicks: [0, 0, 0, 0, 0] },
    { entityType: 'NBFC', name: 'Non-banking financial company (NBFC)', people: [12, 140, 610, 1900, 4210], opens: [15, 180, 800, 2500, 5600], rbiClicks: [1, 9, 40, 110, 300] },
  ],
};

beforeEach(() => {
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [
    { code: 'NBFC', name: 'Non-banking financial company (NBFC)', regulator: 'RBI', loaded: true, attributeSchema: { fields: [] } },
  ] });
  vi.spyOn(adminApi, 'activityByEntityType').mockResolvedValue(BY_TYPE);
});
afterEach(() => vi.restoreAllMocks());

function show(report: ActivityReport, path = '/admin/activity') {
  const activity = vi.spyOn(adminApi, 'activity').mockResolvedValue(report);
  renderPage(<AdminActivityPage />, { path });
  return activity;
}
const rowOf = (title: string) => screen.getByRole('link', { name: title }).closest('tr');

describe('AdminActivityPage', () => {
  it('shows what was read most, and the numbers for each document', async () => {
    show(REPORT);
    expect(await screen.findByText('Most read: KYC Directions, opened by 100 people')).toBeInTheDocument();
    expect(rowOf('KYC Directions')).toHaveTextContent('100');
    expect(rowOf('KYC Directions')).toHaveTextContent('140');
    expect(rowOf('KYC Directions')).toHaveTextContent('25');
    expect(screen.getByRole('link', { name: 'KYC Directions' })).toHaveAttribute('href', '/documents/md-1');
    expect(screen.getByText('141')).toBeInTheDocument(); // total opens
  });

  it('names the tabs as the reader does', async () => {
    show(REPORT);
    expect(await screen.findByText('Linked documents')).toBeInTheDocument();
  });

  it('says "1 person" for one', async () => {
    show({ ...REPORT, documents: [REPORT.documents[1]] });
    expect(await screen.findByText('Most read: Governance Directions, opened by 1 person')).toBeInTheDocument();
  });

  it('asks for the last 7 days, then for the chosen period, all time included', async () => {
    const activity = show(REPORT);
    await screen.findByText(/^Most read/);
    expect(activity).toHaveBeenLastCalledWith(7, undefined);
    fireEvent.click(screen.getByRole('radio', { name: '30 days' }));
    await waitFor(() => expect(activity).toHaveBeenLastCalledWith(30, undefined));
    fireEvent.click(screen.getByRole('radio', { name: 'All time' }));
    await waitFor(() => expect(activity).toHaveBeenLastCalledWith(0, undefined));
    expect(screen.getByTestId('location')).toHaveTextContent('days=0');
  });

  it('narrows to one entity type, or to readers who picked none, and says so', async () => {
    const activity = show(REPORT, '/admin/activity?entityType=NBFC');
    expect(await screen.findByText('Most read by Non-banking financial company (NBFC) readers: KYC Directions, opened by 100 people')).toBeInTheDocument();
    expect(activity).toHaveBeenLastCalledWith(7, 'NBFC');
    expect(screen.getByText('Counts only readers who picked Non-banking financial company (NBFC) on this site.')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Entity type'), { target: { value: 'none' } });
    await waitFor(() => expect(activity).toHaveBeenLastCalledWith(7, 'none'));
    expect(screen.getByText("Counts only readers who haven't picked an entity type.")).toBeInTheDocument();
  });

  it('says so when nothing was opened', async () => {
    show({ documents: [], tabs: [] });
    expect(await screen.findByText('Nobody opened a document in this period.')).toBeInTheDocument();
  });

  it('shows people by entity type for every period, readers with no type last, and switches to opens', async () => {
    show(REPORT);
    const card = (await screen.findByRole('heading', { name: 'By entity type' })).closest('section')!;
    const table = await within(card).findByRole('table', { name: 'People by entity type, for each period' });
    const headers = within(table).getAllByRole('columnheader').map((h) => h.textContent);
    expect(headers).toEqual(['Entity type', 'Today', '7 days', '30 days', '90 days', 'All time']);
    const rows = within(table).getAllByRole('rowheader');
    expect(rows.map((r) => r.textContent)).toEqual(['Non-banking financial company (NBFC)', "Not picked yetReaders who haven't chosen an entity type."]);
    expect(rows[0].closest('tr')).toHaveTextContent('4,210');
    fireEvent.click(within(card).getByRole('radio', { name: 'Opens' }));
    expect(within(card).getByRole('table', { name: 'Opens by entity type, for each period' })).toHaveTextContent('5,600');
  });

  it('filters the page to an entity type from its name in the table', async () => {
    const activity = show(REPORT);
    fireEvent.click(await screen.findByRole('button', { name: 'Show documents read by Non-banking financial company (NBFC) readers' }));
    await waitFor(() => expect(activity).toHaveBeenLastCalledWith(7, 'NBFC'));
    expect(screen.getByTestId('location')).toHaveTextContent('entityType=NBFC');
    await waitFor(() => expect(screen.getByRole('region', { name: 'Documents' })).toHaveFocus());
  });

  it('keeps the rest of the page when the entity type table fails', async () => {
    vi.mocked(adminApi.activityByEntityType).mockRejectedValue(new Error('Could not reach the server.'));
    show(REPORT);
    expect(await screen.findByText('Could not reach the server.')).toBeInTheDocument();
    expect(screen.getByText(/^Most read/)).toBeInTheDocument();
  });

  it('ignores an entity type the site does not have, and shows every type', async () => {
    const activity = show(REPORT, '/admin/activity?entityType=BOGUS');
    expect(await screen.findByText('Most read: KYC Directions, opened by 100 people')).toBeInTheDocument();
    expect(activity).toHaveBeenCalledWith(7, undefined);
    expect(activity).not.toHaveBeenCalledWith(7, 'BOGUS');
    expect(screen.getByRole('combobox', { name: 'Entity type' })).toHaveValue('');
    expect(screen.queryByText(/Counts only readers/)).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('keeps the entity type "none" for readers who have not picked one', async () => {
    const activity = show(REPORT, '/admin/activity?entityType=none');
    expect(await screen.findByText("Counts only readers who haven't picked an entity type.")).toBeInTheDocument();
    expect(activity).toHaveBeenCalledWith(7, 'none');
  });

  it("names the Not picked yet button by the words it shows, and says the card's note once", async () => {
    show(REPORT);
    expect(await screen.findByRole('button', { name: "Not picked yet: show documents read by readers who haven't picked a type" })).toBeInTheDocument();
    expect(screen.getAllByText(/A person is counted once per document per day/)).toHaveLength(1);
  });
});
