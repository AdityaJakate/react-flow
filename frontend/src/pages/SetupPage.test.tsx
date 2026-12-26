import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { Meta } from '../api/types';
import { ProfileProvider } from '../features/profile/profile';
import { documentSummary, matchReason } from '../test/fixtures';
import { SetupPage } from './SetupPage';

const meta: Meta = {
  regulators: [], rbiTextReadOn: '2026-12-22',
  entityTypes: [
    { code: 'NBFC', name: 'Non-banking financial company', regulator: 'RBI', loaded: true, coverage: 'edited', attributeSchema: { fields: [
      { key: 'layer', label: 'Layer', type: 'select', options: ['Base Layer', 'Middle Layer'], required: true },
      { key: 'activities', label: 'What you do', type: 'multi', help: "Leave out anything you're not sure of.",
        options: [{ value: 'goldLoan', label: 'Gold loans' }, { value: 'digitalLending', label: 'Digital lending' }] },
    ] } },
    { code: 'ARC', name: 'Asset reconstruction company', regulator: 'RBI', loaded: true, coverage: 'ai_only', attributeSchema: { fields: [] } },
    { code: 'UCB', name: 'Urban co-operative bank', regulator: 'RBI', loaded: false, coverage: 'none', attributeSchema: { fields: [] } },
  ],
};

function open() {
  vi.spyOn(api, 'meta').mockResolvedValue(meta);
  vi.spyOn(api, 'view').mockResolvedValue({ loaded: true, obligations: [], penalties: [], events: [], documents: [
    documentSummary({ code: 'g', title: 'Gold Loan Directions', match: 'applies', matchReasons: [matchReason()] }),
  ] });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider>
        <MemoryRouter initialEntries={['/setup']}>
          <Routes><Route path="/setup" element={<SetupPage />} /><Route path="/overview" element={<h1>Overview</h1>} /></Routes>
        </MemoryRouter>
      </ProfileProvider>
    </QueryClientProvider>,
  );
}

beforeEach(() => { localStorage.clear(); vi.restoreAllMocks(); });

it('shows how much is written up for each entity type', async () => {
  open();
  expect(await screen.findByText('Edited data pack plus AI write-ups')).toBeInTheDocument();
  expect(screen.getByText('AI write-ups only, not yet reviewed')).toHaveClass('badge-ai');
  expect(screen.getByText('Not loaded yet')).toBeInTheDocument();
  expect(screen.getByText(/Your answers stay in this browser/)).toBeInTheDocument();
});

const answer = async () => {
  fireEvent.click(await screen.findByRole('button', { name: /Non-banking financial company/ }));
  fireEvent.change(screen.getByLabelText(/Layer/), { target: { value: 'Base Layer' } });
};

it('takes a first-time visitor on to their overview after saving', async () => {
  open();
  await answer();
  fireEvent.click(screen.getByRole('button', { name: 'Show what applies to me' }));
  expect(JSON.parse(localStorage.getItem('rbi.profile')!)).toEqual({ entityType: 'NBFC', layer: 'Base Layer', activities: [] });
  expect(await screen.findByRole('heading', { name: 'Overview' })).toBeInTheDocument();
});

it('asks what you do as check chips, saves changed answers, and lists what they match', async () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC', layer: 'Middle Layer' }));
  open();
  fireEvent.click(await screen.findByRole('button', { name: /Non-banking financial company/ }));
  expect(screen.getByRole('group', { name: /What you do/ })).toHaveAccessibleDescription("Leave out anything you're not sure of.");
  fireEvent.change(screen.getByLabelText(/Layer/), { target: { value: 'Base Layer' } });
  fireEvent.click(screen.getByLabelText('Gold loans'));
  fireEvent.click(screen.getByRole('button', { name: 'Show what applies to me' }));
  expect(JSON.parse(localStorage.getItem('rbi.profile')!)).toEqual({ entityType: 'NBFC', layer: 'Base Layer', activities: ['goldLoan'] });
  expect(await screen.findByRole('heading', { name: /What your answers match/ })).toBeInTheDocument();
  expect(screen.getByText('Matched on: What you do, Gold loans.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'See your overview' })).toHaveAttribute('href', '/overview');
});

it('says what an unloaded type will show', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: /Urban co-operative bank/ }));
  expect(screen.getByText(/each marked 'Not matched by your answers: check'/)).toBeInTheDocument();
});
