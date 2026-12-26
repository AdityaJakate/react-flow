import { fireEvent, render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { obligation } from '../test/fixtures';
import { ObligationsPage } from './ObligationsPage';

beforeEach(() => {
  vi.spyOn(api, 'view').mockResolvedValue({
    loaded: true, documents: [], penalties: [],
    obligations: [
      obligation({ code: 'a', title: 'Undated duty', due: { kind: 'undated', para: '9' } }),
      obligation({ code: 'b', title: 'AI duty', sourceTag: { kind: 'AI_UNCHECKED' }, due: { kind: 'recurring', frequency: 'quarterly' }, para: '4' }),
      obligation({ code: 'c', title: 'Dated duty', due: { kind: 'fixed', dueOn: '2099-03-31', text: 'By March 31, 2099' }, para: '12, 14',
                   quote: 'shall keep records', quoteTag: 'RBI_TEXT' }),
    ],
    events: [{ documentCode: 'md-2', documentTitle: 'Governance Directions', title: 'Takes effect', on: '2027-04-01' }],
  });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><ObligationsPage /></MemoryRouter>
    </QueryClientProvider>,
  );
});
afterEach(() => localStorage.clear());

const titles = () => within(screen.getAllByRole('rowgroup')[1]).getAllByRole('row').map((r) => within(r).getAllByRole('button')[0].textContent);

it('sorts fixed dates first and undated duties last', async () => {
  await screen.findByText('Dated duty');
  expect(titles()).toEqual(['Dated duty', 'AI duty', 'Undated duty']);
  expect(screen.getByText('Undated: check para 9')).toBeInTheDocument();
  expect(screen.getByText('Every quarter')).toBeInTheDocument();
});

it('hides unchecked AI duties on request, says how many, and brings them back', async () => {
  await screen.findByText('AI duty');
  expect(screen.getByText(/AI, not checked: read from RBI's text by AI/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('switch', { name: 'Hide unchecked AI' }));
  expect(screen.queryByText('AI duty')).not.toBeInTheDocument();
  expect(screen.getByText(/1 hidden because AI wrote it/)).toBeInTheDocument();
  expect(localStorage.getItem('rbi.hideUncheckedAi')).toBe('true');
  fireEvent.click(screen.getByRole('button', { name: 'Show them' }));
  expect(screen.getByText('AI duty')).toBeInTheDocument();
});

it('marks unchecked AI rows so print leaves them out', async () => {
  const row = (await screen.findByText('AI duty')).closest('tr');
  expect(row).toHaveClass('is-ai-unchecked');
  expect(screen.getByText('Dated duty').closest('tr')).not.toHaveClass('is-ai-unchecked');
});

it('opens a duty from the button in its title, with RBI\'s text and the paragraph', async () => {
  fireEvent.click(await screen.findByRole('button', { name: 'Dated duty' }));
  const panel = screen.getByRole('dialog', { name: 'Dated duty' });
  expect(within(panel).getByText("RBI's text, para 12, 14")).toBeInTheDocument();
  expect(within(panel).getByText('Rule as written: By March 31, 2099')).toBeInTheDocument();
  expect(within(panel).getByRole('link', { name: 'Open the paragraph' })).toHaveAttribute('href', '/documents/md-1?tab=full#para-12');
});

it('lists the takes-effect dates on request', async () => {
  fireEvent.click(await screen.findByRole('button', { name: 'Show takes-effect dates' }));
  expect(screen.getByRole('link', { name: 'Governance Directions' })).toHaveAttribute('href', '/documents/md-2');
  expect(screen.getByText('1 Apr 2027')).toBeInTheDocument();
});
