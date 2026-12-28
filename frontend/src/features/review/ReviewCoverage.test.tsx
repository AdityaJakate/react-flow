import { render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import { renderPage } from '../../test/render';
import { ReviewCoverageCard, ReviewCoverageLine } from './ReviewCoverage';

afterEach(() => vi.restoreAllMocks());

it('says on an entity type card how much an editor has checked', () => {
  render(<ReviewCoverageLine row={{ entityType: 'NBFC', name: 'NBFC', liveDuties: 100, reviewed: 12, percent: 12, targetPercent: 50, targetBy: '2027-03-31' }} />);
  expect(screen.getByText('12% of NBFC duties checked by an editor; target 50% by 31 Mar 2027.')).toBeInTheDocument();
});

it('shows a table per entity type on Help, with a decorative bar', async () => {
  vi.spyOn(api, 'reviewCoverage').mockResolvedValue([
    { entityType: 'NBFC', name: 'Non-banking financial company', liveDuties: 1071, reviewed: 18, percent: 1.7, targetPercent: 50, targetBy: '2027-03-31' },
    { entityType: 'ARC', name: 'Asset reconstruction company', liveDuties: 324, reviewed: 0, percent: 0 },
  ]);
  renderPage(<ReviewCoverageCard />);
  const nbfc = (await screen.findByRole('rowheader', { name: 'Non-banking financial company' })).closest('tr')!;
  expect(within(nbfc).getByText('1,071')).toBeInTheDocument();
  expect(within(nbfc).getByText('18 (1.7%)')).toBeInTheDocument();
  expect(within(nbfc).getByText('50% by 31 Mar 2027')).toBeInTheDocument();
  expect(nbfc.querySelector('.coverage-bar')).toHaveAttribute('aria-hidden');
  const arc = screen.getByRole('rowheader', { name: 'Asset reconstruction company' }).closest('tr')!;
  expect(within(arc).getByText('None set')).toBeInTheDocument();
  expect(screen.getByText('Everything else is marked “AI draft · not checked” or “Passed automatic checks · not read by a person”.')).toBeInTheDocument();
});
