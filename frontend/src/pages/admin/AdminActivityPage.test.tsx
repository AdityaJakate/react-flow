import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { adminApi, type ActivityReport } from '../../api/admin';
import { AdminActivityPage } from './AdminActivityPage';

const REPORT: ActivityReport = {
  documents: [
    { documentCode: 'md-1', title: 'KYC Directions', type: 'Master Direction', people: 100, opens: 140, rbiClicks: 25 },
    { documentCode: 'md-2', title: 'Governance Directions', type: 'Master Direction', people: 1, opens: 1, rbiClicks: 0 },
  ],
  tabs: [{ tab: 'summary', clicks: 12 }, { tab: 'linked', clicks: 3 }],
};

function show(report: ActivityReport) {
  const activity = vi.spyOn(adminApi, 'activity').mockResolvedValue(report);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><AdminActivityPage /></MemoryRouter>
    </QueryClientProvider>,
  );
  return activity;
}
const rowOf = (title: string) => screen.getByRole('link', { name: title }).closest('tr');

afterEach(() => vi.restoreAllMocks());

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

  it('asks for the last 7 days, then for the chosen period', async () => {
    const activity = show(REPORT);
    await screen.findByText(/^Most read/);
    expect(activity).toHaveBeenLastCalledWith(7);
    fireEvent.click(screen.getByRole('radio', { name: '1 month' }));
    expect(activity).toHaveBeenLastCalledWith(30);
  });

  it('says so when nothing was opened', async () => {
    show({ documents: [], tabs: [] });
    expect(await screen.findByText('Nobody opened a document in this period.')).toBeInTheDocument();
  });
});
