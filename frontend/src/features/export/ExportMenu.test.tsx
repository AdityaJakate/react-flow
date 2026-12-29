import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ApiError, api } from '../../api/client';
import { obligation } from '../../test/fixtures';
import { renderPage, saveProfile } from '../../test/render';
import { ExportMenu } from './ExportMenu';

const rows = [obligation(), obligation({ code: 'b', sourceTag: { kind: 'AI_UNCHECKED' } })];
const gate = { met: false, reasons: [], line: 'This register is still being checked: 55.7% of duties have no due date yet.' };
let clicked: string[];

beforeEach(() => {
  clicked = [];
  URL.createObjectURL = vi.fn(() => 'blob:x');
  URL.revokeObjectURL = vi.fn();
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { clicked.push(this.download); });
});
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

const open = (props: Partial<Parameters<typeof ExportMenu>[0]> = {}, path = '/obligations') => {
  renderPage(<ExportMenu obligations={rows} {...props} />, { path });
  fireEvent.click(screen.getByRole('button', { name: 'Export' }));
};

it('opens a popover with both files, the scope it uses and the gate line', () => {
  saveProfile({ entityType: 'NBFC' });
  open({ gate });
  expect(screen.getByRole('button', { name: 'Export' })).toHaveAttribute('aria-expanded', 'true');
  // Real links to the files, with the page's settings, so "Save link as" works too.
  expect(screen.getByRole('link', { name: /Excel \(CSV\)/ }).getAttribute('href')).toMatch(/^\/api\/export\/register\.csv\?profile=.+&scope=mine&includeUncheckedAi=false$/);
  expect(screen.getByRole('link', { name: /Calendar \(\.ics\)/ })).toHaveAttribute('download');
  expect(screen.getByText("Uses this page's setting: Applies to me.")).toBeInTheDocument();
  expect(screen.getByText(gate.line)).toBeInTheDocument();
  expect(screen.getByText('AI drafts are left out. Dated returns, prohibitions and board approvals reach the calendar only once an editor has checked them.')).toBeInTheDocument();
  // No way to put AI drafts in: they are always left out.
  expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
});

it('downloads with the page scope, leaves AI drafts out, closes and says so', async () => {
  saveProfile({ entityType: 'NBFC' });
  const download = vi.spyOn(api, 'download').mockResolvedValue({ blob: new Blob(['x']), filename: 'rbi-simplify-register-2026-12-26.csv' });
  open();
  fireEvent.click(screen.getByRole('link', { name: /Excel \(CSV\)/ }));
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Excel file downloaded'));
  expect(download.mock.calls[0][0]).toMatch(/^\/api\/export\/register\.csv\?profile=.+&scope=mine&includeUncheckedAi=false$/);
  expect(clicked).toEqual(['rbi-simplify-register-2026-12-26.csv']);
  expect(screen.queryByRole('group', { name: 'Export' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Export' })).toHaveFocus();
});

it('uses All from the address, and still leaves AI drafts out', async () => {
  saveProfile({ entityType: 'NBFC' });
  const download = vi.spyOn(api, 'download').mockResolvedValue({ blob: new Blob(['x']) });
  open({}, '/obligations?scope=all');
  expect(screen.getByText("Uses this page's setting: All.")).toBeInTheDocument();
  fireEvent.click(screen.getByRole('link', { name: /Calendar/ }));
  await waitFor(() => expect(download).toHaveBeenCalledWith('/api/export/calendar.ics?scope=all&includeUncheckedAi=false'));
  // No name from the server: our own.
  await waitFor(() => expect(clicked[0]).toMatch(/^rbi-simplify-dates-\d{4}-\d{2}-\d{2}\.ics$/));
});

it('counts a duty that passed the automatic checks as one that goes in', () => {
  open({ obligations: [obligation({ sourceTag: { kind: 'AUTO_CHECKED' } })] });
  expect(screen.queryByText('Nothing to export with these settings.')).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Excel/ })).not.toHaveAttribute('aria-disabled');
});

it('says when there is nothing to export', () => {
  open({ obligations: [obligation({ sourceTag: { kind: 'AI_UNCHECKED' } })] });
  expect(screen.getByText('Nothing to export with these settings.')).toBeInTheDocument();
  const download = vi.spyOn(api, 'download');
  expect(screen.getByRole('link', { name: /Excel/ })).toHaveAttribute('aria-disabled', 'true');
  expect(screen.getByRole('link', { name: /Calendar/ })).toHaveAttribute('aria-disabled', 'true');
  fireEvent.click(screen.getByRole('link', { name: /Excel/ }));
  expect(download).not.toHaveBeenCalled();
});

it('shows Preparing while the file is made, and the 429 message when refused', async () => {
  let fail!: (e: unknown) => void;
  vi.spyOn(api, 'download').mockReturnValue(new Promise((_, reject) => { fail = reject; }));
  open();
  fireEvent.click(screen.getByRole('link', { name: /Excel/ }));
  expect(screen.getByRole('link', { name: /Preparing/ })).toHaveAttribute('aria-busy', 'true');
  expect(screen.getByRole('link', { name: /Calendar/ })).toHaveAttribute('aria-disabled', 'true');
  fail(new ApiError(429, ''));
  expect(await screen.findByRole('alert')).toHaveTextContent('Too many downloads in a short time. Try again in a minute.');
});

it('closes on Escape, back on the button', () => {
  open();
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.queryByRole('group', { name: 'Export' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Export' })).toHaveFocus();
});

it("says the file doesn't follow the page's own filters", () => {
  open({ filtered: true });
  expect(screen.getByText('The file holds every duty for this setting, not only the ones these filters show.')).toBeInTheDocument();
});

it('shows the short terms at the first export only, then just a link to them', async () => {
  vi.spyOn(api, 'download').mockResolvedValue({ blob: new Blob(['x']) });
  const first = renderPage(<ExportMenu obligations={rows} />, { path: '/obligations' });
  fireEvent.click(screen.getByRole('button', { name: 'Export' }));
  expect(screen.getByText(/^RBI Simplify is a reading aid\. RBI's own text always prevails, and you decide what applies to you\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Read the full terms of use' })).toHaveAttribute('href', '/terms');
  fireEvent.click(screen.getByRole('link', { name: /Excel \(CSV\)/ }));
  await waitFor(() => expect(screen.getByTestId('live-region')).toHaveTextContent('Excel file downloaded'));
  first.unmount();
  renderPage(<ExportMenu obligations={rows} />, { path: '/obligations' });
  fireEvent.click(screen.getByRole('button', { name: 'Export' }));
  expect(screen.queryByText(/RBI Simplify is a reading aid/)).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'terms of use' })).toHaveAttribute('href', '/terms');
});
