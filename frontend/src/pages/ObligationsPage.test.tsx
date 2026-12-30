import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { addDays, isoDay } from '../api/format';
import { ProfileProvider } from '../features/profile/profile';
import { obligation } from '../test/fixtures';
import { ObligationsPage } from './ObligationsPage';

const soon = addDays(isoDay(), 10);

function Location() { const l = useLocation(); return <p data-testid="search">{l.search}</p>; }

function open(path = '/obligations') {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider><MemoryRouter initialEntries={[path]}><ObligationsPage /><Location /></MemoryRouter></ProfileProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.spyOn(api, 'digest').mockResolvedValue({ available: false });
  vi.spyOn(api, 'view').mockResolvedValue({
    loaded: true, documents: [], penalties: [],
    obligations: [
      obligation({ code: 'a', title: 'Undated duty', due: { kind: 'undated', para: '9' }, dutyType: 'policy', functions: ['board'] }),
      obligation({ code: 'b', title: 'AI duty', sourceTag: { kind: 'AI_UNCHECKED' }, due: { kind: 'recurring', frequency: 'quarterly' }, para: '4',
                   dutyType: 'return', functions: ['cco', 'acb'], classifiedBy: 'ai' }),
      obligation({ code: 'c', title: 'Dated duty', due: { kind: 'fixed', dueOn: '2099-03-31', text: 'By March 31, 2099' }, para: '12, 14',
                   quote: 'shall keep records', quoteTag: 'RBI_TEXT', penalisedTheme: true }),
      obligation({ code: 'd', title: 'Soon duty', due: { kind: 'fixed', dueOn: soon }, dutyType: 'return', functions: ['cco'] }),
    ],
    events: [{ documentCode: 'md-2', documentTitle: 'Governance Directions', title: 'Takes effect', on: '2027-04-01' }],
  });
});
afterEach(() => { localStorage.clear(); vi.restoreAllMocks(); });

const titles = () => within(screen.getAllByRole('rowgroup')[1]).getAllByRole('row').map((r) => within(r).getAllByRole('button')[0].textContent);

it('sorts fixed dates first and undated duties last', async () => {
  open();
  await screen.findByText('Dated duty');
  expect(titles()).toEqual(['Soon duty', 'Dated duty', 'AI duty', 'Undated duty']);
  expect(screen.getByText('Undated: check para 9')).toBeInTheDocument();
  expect(screen.getByText('Every quarter')).toBeInTheDocument();
});

it('hides unchecked AI duties on request, says how many, and brings them back', async () => {
  open();
  await screen.findByText('AI duty');
  expect(screen.getByText(/AI draft · not checked: read from RBI's text by AI/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('switch', { name: 'Hide unchecked AI' }));
  expect(screen.queryByText('AI duty')).not.toBeInTheDocument();
  expect(screen.getByText(/1 hidden because AI wrote it/)).toBeInTheDocument();
  expect(localStorage.getItem('rbi.hideUncheckedAi')).toBe('true');
  fireEvent.click(screen.getByRole('button', { name: 'Show them' }));
  expect(screen.getByText('AI duty')).toBeInTheDocument();
});

it('marks unchecked AI rows so print leaves them out', async () => {
  open();
  const row = (await screen.findByText('AI duty')).closest('tr');
  expect(row).toHaveClass('is-ai-unchecked');
  expect(screen.getByText('Dated duty').closest('tr')).not.toHaveClass('is-ai-unchecked');
});

it('opens a duty from the button in its title, with RBI\'s text and the paragraph', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Dated duty' }));
  const panel = screen.getByRole('dialog', { name: 'Dated duty' });
  expect(within(panel).getByText("RBI's text, para 12, 14")).toBeInTheDocument();
  expect(within(panel).getByText('Rule as written: By March 31, 2099')).toBeInTheDocument();
  expect(within(panel).getByRole('link', { name: 'Open the paragraph' })).toHaveAttribute('href', '/documents/md-1?tab=full#para-12');
  expect(within(panel).getByText("RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
});

it('lists the takes-effect dates on request', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Show takes-effect dates' }));
  expect(screen.getByRole('link', { name: 'Governance Directions' })).toHaveAttribute('href', '/documents/md-2');
  expect(screen.getByText('1 Apr 2027')).toBeInTheDocument();
});

it('shows duty type and who, with no priority', async () => {
  open();
  await screen.findByText('AI duty');
  expect(screen.getByRole('button', { name: /Duty type/ })).toBeInTheDocument();
  expect(screen.queryByText('Priority')).not.toBeInTheDocument();
  const row = screen.getByText('AI duty').closest('tr')!;
  expect(within(row).getByText('Return')).toBeInTheDocument();
  expect(within(row).getByText('Chief Compliance Officer')).toBeInTheDocument();
  const dated = screen.getByText('Dated duty').closest('tr')!;
  expect(within(dated).getByText('No function named')).toBeInTheDocument();
  expect(within(dated).getByText(/RBI has penalised this theme/)).toBeInTheDocument();
});

it('filters by due window, duty type, who and penalised theme, kept in the address', async () => {
  open('/obligations?type=return');
  await screen.findByText('AI duty');
  expect(titles()).toEqual(['Soon duty', 'AI duty']);
  expect(screen.getByText('2 of 4 obligations')).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText('Who'), { target: { value: 'acb' } });
  expect(titles()).toEqual(['AI duty']);
  expect(screen.getByTestId('search')).toHaveTextContent('?type=return&who=acb');

  fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
  expect(titles()).toHaveLength(4);
  expect(screen.getByTestId('search')).toBeEmptyDOMElement();

  fireEvent.click(screen.getByRole('radio', { name: 'Next 30 days' }));
  expect(titles()).toEqual(['Soon duty']);
  fireEvent.click(screen.getByRole('radio', { name: 'Undated' }));
  expect(titles()).toEqual(['Undated duty']);
  fireEvent.click(screen.getByRole('radio', { name: 'All' }));

  fireEvent.click(screen.getByRole('switch', { name: 'Themes RBI has penalised' }));
  expect(titles()).toEqual(['Dated duty']);
  expect(screen.getByTestId('search')).toHaveTextContent('?penalised=1');
});

it('says when nothing matches, with a way back', async () => {
  open('/obligations?type=prohibition');
  expect(await screen.findByText('No obligations match these filters')).toBeInTheDocument();
  fireEvent.click(screen.getAllByRole('button', { name: 'Clear filters' })[1]);
  expect(titles()).toHaveLength(4);
});

it('shows whose duty a line is when an editor moved it to another bearer and that change waits for a second check', async () => {
  const moved = obligation({ code: 'm', title: 'Customer gives the details', bearer: 'customer', functions: [], sourceTag: { kind: 'SECOND_CHECK_PENDING', secondCheckReason: 'edit' } });
  const view = await api.view({});
  vi.mocked(api.view).mockResolvedValue({ ...view, obligations: [...view.obligations, moved] });
  open();
  const row = (await screen.findByText('Customer gives the details')).closest('tr')!;
  expect(within(row).getByText('The customer')).toBeInTheDocument();
  expect(within(row).queryByText('No function named')).not.toBeInTheDocument();
  // An entity's duty shows its functions as before.
  expect(within(screen.getByText('Dated duty').closest('tr')!).queryByText('The entity')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Customer gives the details' }));
  const panel = screen.getByRole('dialog', { name: 'Customer gives the details' });
  expect(within(panel).getByText('Who').nextSibling).toHaveTextContent('The customer');
  expect(within(panel).getByText('Still in the register: the change of who must do it waits for a second editor.')).toBeInTheDocument();
});

it('shows the duty type, who sorted it, who and the penalties link in the panel', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'AI duty' }));
  const panel = screen.getByRole('dialog', { name: 'AI duty' });
  expect(within(panel).getByText('Return')).toBeInTheDocument();
  expect(within(panel).getByText('Sorted by AI · not checked')).toBeInTheDocument();
  expect(within(panel).getByText('Audit Committee of the Board')).toBeInTheDocument();
  expect(within(panel).queryByText('Penalties')).not.toBeInTheDocument();
  fireEvent.click(within(panel).getByRole('button', { name: 'Close' }));

  fireEvent.click(screen.getByRole('button', { name: 'Dated duty' }));
  const dated = screen.getByRole('dialog', { name: 'Dated duty' });
  expect(within(dated).getByRole('link', { name: 'See penalties on this document' })).toHaveAttribute('href', '/documents/md-1?tab=penalties');
});

it('asks for the whole register when the scope is All', async () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC' }));
  open('/obligations?scope=all');
  await screen.findByText('AI duty');
  expect(api.view).toHaveBeenCalledWith(undefined);
});

it('offers the Export menu and the Returns list from the page', async () => {
  open();
  await screen.findByText('Dated duty');
  expect(screen.getByRole('button', { name: 'Export' })).toHaveAttribute('aria-expanded', 'false');
  expect(screen.getByRole('navigation', { name: 'Obligations' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Returns to RBI' })).toHaveAttribute('href', '/returns');
});

it("shows the register's gate line from GET /api/digest in the Export menu, even where mail isn't set up", async () => {
  const line = 'This register is still being checked: 55.7% of duties have no due date yet.';
  vi.mocked(api.digest).mockResolvedValue({ available: false, gate: { met: false, reasons: [], line } });
  open();
  await screen.findByText('Dated duty');
  fireEvent.click(screen.getByRole('button', { name: 'Export' }));
  expect(await within(screen.getByRole('group', { name: 'Export' })).findByText(line)).toHaveClass('banner');
});

it('says who a duty covers in the panel, and opens Looks wrong there', async () => {
  vi.mocked(api.view).mockResolvedValue({ loaded: true, documents: [], penalties: [], events: [],
    obligations: [obligation({ code: 'w', title: 'Covered duty', applicabilityFrom: 'inherited' })] });
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Covered duty' }));
  const panel = screen.getByRole('dialog', { name: 'Covered duty' });
  expect(within(panel).getByText('Inherited from the document')).toBeInTheDocument();
  expect(within(panel).getByRole('link', { name: /See why/ })).toHaveAttribute('href', '/documents/md-1');
  const report = within(panel).getByRole('button', { name: 'Looks wrong' });
  fireEvent.click(report);
  expect(report).toHaveAttribute('aria-expanded', 'true');
  expect(within(panel).getByRole('radio', { name: 'The date or deadline' })).toHaveFocus();
  expect(within(panel).getByText('About: Covered duty')).toBeInTheDocument();
});

it('offers to follow the duty type, Who and search set in the register', async () => {
  open('/obligations?type=policy&who=board');
  await screen.findByRole('button', { name: 'Undated duty' });
  const row = screen.getByText('Follow:').parentElement!;
  fireEvent.click(within(row).getByRole('button', { name: 'Policy duties' }));
  expect(within(row).getByRole('button', { name: 'Policy duties' })).toHaveAttribute('aria-pressed', 'true');
  expect(within(row).getByRole('button', { name: 'Board duties' })).toHaveAttribute('aria-pressed', 'false');
  expect(JSON.parse(localStorage.getItem('rbi.following')!)[0]).toMatchObject({ kind: 'dutyType', value: 'policy', label: 'Policy duties' });
  fireEvent.change(screen.getByRole('textbox', { name: 'Search obligations' }), { target: { value: 'outsourcing' } });
  expect(await within(row).findByRole('button', { name: '"outsourcing"' })).toBeInTheDocument();
});

it('shows no follow row without a duty type, Who or search', async () => {
  open();
  await screen.findByRole('button', { name: 'Undated duty' });
  expect(screen.queryByText('Follow:')).not.toBeInTheDocument();
});

it('shows clause addresses and a carve-out that may narrow who a duty covers (phase 3)', async () => {
  // As /api/view sends them: the address in reader form, the carve-out with its kind and line, and no terms.
  const narrowed = obligation({ code: 'e', title: 'Narrowed duty', address: 'Ch IV, 2(1)(b)', para: 'IV/2', applicabilityFrom: 'inherited',
    carveOut: { address: 'Para 5.1 proviso', entityTypes: ['Upper Layer NBFCs'], kind: 'only', confirmed: false,
      line: 'Who it covers may be narrower: see para 5.1 proviso' } });
  const excluded = obligation({ code: 'f', title: 'Excluded duty', address: 'Para 5', para: '5', applicabilityFrom: 'carve_out',
    carveOut: { address: 'Para 5', entityTypes: ['Base Layer NBFCs'], kind: 'excludes', confirmed: true, line: "Doesn't cover Base Layer NBFCs, as para 5 says" } });
  const view = await api.view();
  vi.mocked(api.view).mockResolvedValue({ ...view, obligations: [...view.obligations, narrowed, excluded] });
  open();
  const row = (await screen.findByRole('button', { name: 'Narrowed duty' })).closest('tr')!;
  expect(row).toHaveTextContent('Who it covers may be narrower: see para 5.1 proviso');
  expect(row).toHaveTextContent('KYC Directions · Ch IV, 2(1)(b)');
  fireEvent.click(within(row).getByRole('button', { name: 'Narrowed duty' }));
  const panel = screen.getByRole('dialog', { name: 'Narrowed duty' });
  expect(panel).toHaveTextContent('KYC Directions, Ch IV, 2(1)(b)');
  expect(within(panel).getByRole('note')).toHaveTextContent('Who it covers may be narrower: see para 5.1 proviso');
  fireEvent.click(screen.getByRole('button', { name: 'Excluded duty' }));
  const other = screen.getByRole('dialog', { name: 'Excluded duty' });
  expect(other).toHaveTextContent("Doesn't cover Base Layer NBFCs, as para 5 says");
  expect(other).not.toHaveTextContent(/covers only/i);
  expect(other).toHaveTextContent('KYC Directions, para 5');
});
