import { screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../api/client';
import { renderPage } from '../test/render';
import { ReportStatusPage } from './ReportStatusPage';

afterEach(() => vi.restoreAllMocks());

const show = () => renderPage(<ReportStatusPage />, { path: '/reports/tok-1', route: '/reports/:token' });

it("shows where the report is, the editor's note and what the reader picked, never the contact", async () => {
  const status = vi.spyOn(api, 'reportStatus').mockResolvedValue({
    type: 'date_or_deadline', typeLabel: 'A date or deadline is wrong', status: 'being_checked', statusLabel: 'Being checked',
    statusNote: "An editor is reading RBI's paragraph.", createdAt: '2026-12-24T05:00:00Z', statusChangedAt: '2026-12-26T05:00:00Z',
    obligationTitle: 'Report frauds', documentTitle: 'Fraud Directions',
  });
  show();
  expect(await screen.findByRole('heading', { name: 'Status: Being checked' })).toBeInTheDocument();
  expect(status).toHaveBeenCalledWith('tok-1');
  expect(screen.getByText('About: Report frauds · Fraud Directions')).toBeInTheDocument();
  const steps = screen.getByRole('list', { name: 'Where your report is' });
  expect(within(steps).getAllByRole('listitem').map((li) => li.querySelector('.progress-label')!.textContent)).toEqual(['Received', 'Being checked', 'Fixed or No change']);
  expect(within(steps).getByText('Being checked').closest('li')).toHaveAttribute('aria-current', 'step');
  expect(screen.getByText("An editor is reading RBI's paragraph.")).toBeInTheDocument();
  expect(screen.getByText('A date or deadline is wrong')).toBeInTheDocument();
  expect(screen.getByText('26 Dec 2026')).toBeInTheDocument();
  expect(screen.getByText(/This page never shows your email/)).toBeInTheDocument();
});

it('says when the link finds no report', async () => {
  vi.spyOn(api, 'reportStatus').mockRejectedValue(new ApiError(404, 'Not found'));
  show();
  expect(await screen.findByText("We can't find this report")).toBeInTheDocument();
});
