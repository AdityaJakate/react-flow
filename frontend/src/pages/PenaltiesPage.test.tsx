import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { PenaltiesResult, PenaltyRow } from '../api/types';
import { renderPage } from '../test/render';
import { PenaltiesPage } from './PenaltiesPage';

const row = (r: Partial<PenaltyRow> = {}): PenaltyRow => ({
  code: 'p1', orderDate: '2026-11-20', entityName: 'Fusion Finance Limited', amountLakh: 3.1, finding: 'Did not review risk categories.',
  documentCode: 'md-1', documentTitle: 'KYC Directions', para: '38', ruleNote: 'In short: review risk categories.', steps: ['Review them'],
  pressUrl: 'https://rbi.org.in/pr', entityGroup: 'NBFC', entityGroupLabel: 'NBFCs', themes: [{ key: 'doc:md-1', label: 'KYC Directions' }],
  paraTag: 'OUR_MAPPING', textSays: [{ text: 'Issued under sections 45JA and 45L of the RBI Act.', paras: ['1'], kind: 'direction_power' }], ...r,
});
const power = { act: 'Reserve Bank of India Act, 1934', section: 'Section 58G(1)(b) read with Section 58B(5)(aa)',
  label: "RBI's power to fine an NBFC for not following its directions", sourceUrl: 'https://rbi.org.in/Scripts/PublicationsView.aspx?id=6449', readOn: '2026-12-26' };
const result = (r: Partial<PenaltiesResult> = {}): PenaltiesResult => ({
  total: 8, shown: 8, sampleNote: '8 penalties loaded; too few to read a trend', tooFewForTrend: true, powers: [],
  groups: [
    { code: 'BANK', label: 'Banks', entityTypes: ['SCB'], count: 0, powers: [] },
    { code: 'NBFC', label: 'NBFCs', entityTypes: ['NBFC'], count: 8, powers: [power] },
    { code: 'RRB', label: 'Regional rural banks', entityTypes: [], count: 0, powers: [] },
  ],
  themes: [{ key: 'doc:md-1', label: 'KYC Directions', kind: 'document', count: 4 }, { key: 'duty:process', label: 'Process', kind: 'duty_type', count: 4 }],
  rows: [row(), row({ code: 'p2', entityName: 'Other Capital Ltd', documentCode: undefined, documentTitle: undefined, para: undefined, paraTag: undefined })],
  mappingNote: "Entity type and theme are our mapping from the entity's name and the linked document. RBI's press release is the source.",
  ...r,
});

beforeEach(() => {
  vi.spyOn(api, 'penalties').mockImplementation(async (f = {}) => (f.entityGroup === 'NBFC'
    ? result({ entityGroup: 'NBFC', powers: [power], sampleNote: '8 penalties loaded for NBFCs; too few to read a trend' })
    : f.entityGroup === 'RRB' ? result({ entityGroup: 'RRB', rows: [], shown: 0, sampleNote: '0 penalties loaded for regional rural banks; too few to read a trend' })
      : result()));
});
afterEach(() => { vi.restoreAllMocks(); });

it('lists penalties with our entity type and paragraph mapping, and the sample size', async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties' });
  const first = (await screen.findByRole('button', { name: 'Fusion Finance Limited' })).closest('tr')!;
  expect(within(first).getByText('NBFCs')).toBeInTheDocument();
  expect(within(first).getByText('KYC Directions · para 38')).toBeInTheDocument();
  expect(within(screen.getByText('Other Capital Ltd').closest('tr')!).getByText('Not mapped')).toBeInTheDocument();
  expect(screen.getByText('8 penalties loaded; too few to read a trend.')).toHaveAttribute('aria-live', 'polite');
  expect(screen.getByText(/Entity type and theme are our mapping/)).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: /Our paragraph mapping/ })).toBeInTheDocument();
  expect(screen.queryByRole('region', { name: 'The section RBI penalises under' })).not.toBeInTheDocument();
});

it('filters by entity type in the address and shows the checked statutory section', async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties' });
  fireEvent.change(await screen.findByLabelText('Entity type'), { target: { value: 'NBFC' } });
  const card = await screen.findByRole('region', { name: 'The section RBI penalises under' });
  expect(within(card).getByText("RBI's power to penalise NBFCs: Reserve Bank of India Act, 1934, Section 58G(1)(b) read with Section 58B(5)(aa).")).toBeInTheDocument();
  expect(within(card).getByRole('link', { name: "Read the Act on RBI's website (opens RBI's website)" })).toHaveAttribute('href', power.sourceUrl);
  expect(within(card).getByText('Read on 26 Dec 2026')).toBeInTheDocument();
  expect(await screen.findByText('8 penalties loaded for NBFCs; too few to read a trend.')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('/penalties?entity=NBFC');
  expect(api.penalties).toHaveBeenLastCalledWith({ entityGroup: 'NBFC', theme: undefined });
});

it("says when no section is checked for a group, and what to try when nothing matches", async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties?entity=RRB&theme=duty:process' });
  expect(await screen.findByText("We haven't checked which section lets RBI penalise regional rural banks yet.")).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'No penalties match these filters' })).toBeInTheDocument();
  expect(screen.getByText('Try All themes.')).toBeInTheDocument();
  expect(api.penalties).toHaveBeenCalledWith({ entityGroup: 'RRB', theme: 'duty:process' });
});

it('ignores an unknown entity type in the address rather than asking the server', async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties?entity=BANKS' });
  await screen.findByRole('button', { name: 'Fusion Finance Limited' });
  expect(api.penalties).toHaveBeenCalledWith({ entityGroup: undefined, theme: undefined });
});

it("labels our mappings in the panel, and shows the text's notes as what the text says, not the penalty section", async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties' });
  fireEvent.click(await screen.findByRole('button', { name: 'Fusion Finance Limited' }));
  const panel = screen.getByRole('dialog', { name: 'Fusion Finance Limited' });
  expect(within(panel).getByText('Entity type').nextElementSibling).toHaveTextContent(/NBFCs\s*Our mapping/);
  expect(within(panel).getByRole('link', { name: 'KYC Directions · para 38' })).toHaveAttribute('href', '/documents/md-1?tab=full#para-38');
  const says = within(panel).getByText('What the text says').nextElementSibling as HTMLElement;
  expect(within(says).getByText(/Issued under sections 45JA/)).toBeInTheDocument();
  expect(within(says).getByText(/not the section of this penalty/)).toBeInTheDocument();
  expect(within(says).getByText(/In short: review risk categories/)).toBeInTheDocument();
  expect(within(panel).queryByText('The rule')).not.toBeInTheDocument();
});

it('keeps a theme from an old link shown as chosen, though no penalty has it now', async () => {
  renderPage(<PenaltiesPage />, { path: '/penalties?theme=doc:gone' });
  expect(await screen.findByRole('combobox', { name: /Theme/ })).toHaveValue('doc:gone');
});
