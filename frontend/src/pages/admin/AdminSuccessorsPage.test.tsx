import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi, type SuccessorsPage } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminSuccessorsPage } from './AdminSuccessorsPage';

const PAGE: SuccessorsPage = {
  items: [{
    code: 'ai-mc-100-3', title: 'Report frauds within 21 days', documentCode: 'mc-100', documentTitle: 'Master Circular on Frauds', para: '4.1',
    quote: 'Banks shall report frauds within 21 days.', cause: 'document_ended', endKind: 'Superseded', successor: { kind: 'unknown' },
    decidedAt: '2026-12-01T05:00:00Z', actor: 'rules',
    candidates: [
      { code: 'ai-md-14020-7', title: 'Report frauds within 7 days', documentCode: 'md-14020', documentTitle: 'Fraud Directions', score: 0.62 },
      { code: 'ai-md-14020-9', title: 'Keep fraud records', documentCode: 'md-14020', score: 0.2 },
    ],
  }],
  page: 0, size: 50, total: 1, counts: { unknown: 1, carried_into: 40, changed_in: 9, dropped_by_rbi: 3, editor: 5 },
};

afterEach(() => { vi.restoreAllMocks(); toast.dismiss(); });
const open = (path = '/admin/successors') => renderPage(<AdminSuccessorsPage />, { path });
const kind = async (name: RegExp) => within(await screen.findByRole('group', { name: 'Where it went' })).getByRole('radio', { name });

it('lists duties whose successor is unknown, with why they retired and the likely successors', async () => {
  vi.spyOn(adminApi, 'successors').mockResolvedValue(PAGE);
  open();
  const card = (await screen.findByRole('link', { name: 'Report frauds within 21 days' })).closest('section')!;
  expect(adminApi.successors).toHaveBeenCalledWith('unknown', 0, 50);
  expect(within(card).getByRole('link', { name: 'Report frauds within 21 days' })).toHaveAttribute('href', '/admin/review?ob=ai-mc-100-3');
  expect(card).toHaveTextContent('ai-mc-100-3 · Master Circular on Frauds · Para 4.1 · Its document ended (superseded)');
  expect(card).toHaveTextContent("Where it went isn't known yet");
  expect(card).toHaveTextContent('Decided 1 Dec 2026');
  expect(card).toHaveTextContent('by the rules');
  expect(within(card).getByRole('radio', { name: /Not known yet/ })).toBeChecked();
  expect(screen.getByRole('radio', { name: 'Not known yet (1)' })).toHaveAttribute('aria-checked', 'true');
});

it('saves a successor picked from the likely ones, with a note', async () => {
  vi.spyOn(adminApi, 'successors').mockResolvedValue(PAGE);
  vi.spyOn(adminApi, 'setSuccessor').mockResolvedValue(PAGE.items[0]);
  open();
  fireEvent.click(await kind(/^Carried into/));
  const likely = screen.getByRole('group', { name: 'Likely successors' });
  expect(within(likely).getByRole('radio', { name: /Report frauds within 7 days/ })).toBeChecked();
  expect(likely).toHaveTextContent('ai-md-14020-7 · Fraud Directions · 62% words shared');
  fireEvent.click(within(likely).getByRole('radio', { name: /Keep fraud records/ }));
  fireEvent.change(screen.getByLabelText('Note (optional)'), { target: { value: 'Renumbered.' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  await waitFor(() => expect(adminApi.setSuccessor).toHaveBeenCalledWith('ai-mc-100-3', { kind: 'carried_into', successorCode: 'ai-md-14020-9', note: 'Renumbered.' }));
});

it('takes a typed code, needs one for carried into, and sends none for dropped by RBI', async () => {
  vi.spyOn(adminApi, 'successors').mockResolvedValue({ ...PAGE, items: [{ ...PAGE.items[0], candidates: [] }] });
  vi.spyOn(adminApi, 'setSuccessor').mockResolvedValue(PAGE.items[0]);
  open();
  fireEvent.click(await kind(/^Changed in/));
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  const box = screen.getByLabelText('Code of the live duty it went into');
  expect(box).toHaveFocus();
  expect(screen.getByText('Pick the live duty it went into, or type its code.')).toBeInTheDocument();
  fireEvent.change(box, { target: { value: ' ai-md-1-2 ' } });
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  await waitFor(() => expect(adminApi.setSuccessor).toHaveBeenLastCalledWith('ai-mc-100-3', { kind: 'changed_in', successorCode: 'ai-md-1-2' }));
  // Saved: the form closes and the keyboard goes to the button that opens it again.
  const again = await screen.findByRole('button', { name: 'Change where it went' });
  await waitFor(() => expect(again).toHaveFocus());
  fireEvent.click(again);
  fireEvent.click(await kind(/^Dropped by RBI/));
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  await waitFor(() => expect(adminApi.setSuccessor).toHaveBeenLastCalledWith('ai-mc-100-3', { kind: 'dropped_by_rbi' }));
});

it("shows the server's reason for a refused successor", async () => {
  vi.spyOn(adminApi, 'successors').mockResolvedValue(PAGE);
  vi.spyOn(adminApi, 'setSuccessor').mockRejectedValue(new ApiError(400, 'ai-md-9 is not a live duty.'));
  open();
  fireEvent.click(await kind(/^Carried into/));
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  expect(await screen.findByText('ai-md-9 is not a live duty.')).toBeInTheDocument();
});

it('lists settled ones with a way to change them, and filters through the address', async () => {
  vi.spyOn(adminApi, 'successors').mockResolvedValue({ ...PAGE, items: [{ ...PAGE.items[0], successor: { kind: 'carried_into', code: 'ai-md-14020-7', documentCode: 'md-14020' } }] });
  open('/admin/successors?state=carried_into');
  expect(await screen.findByRole('button', { name: 'Change where it went' })).toBeInTheDocument();
  expect(adminApi.successors).toHaveBeenCalledWith('carried_into', 0, 50);
  expect(screen.getByRole('link', { name: 'ai-md-14020-7' })).toHaveAttribute('href', '/admin/review?ob=ai-md-14020-7');
  fireEvent.click(screen.getByRole('radio', { name: 'All' }));
  await waitFor(() => expect(adminApi.successors).toHaveBeenLastCalledWith('all', 0, 50));
});

it('says so on an older server', async () => {
  vi.spyOn(adminApi, 'successors').mockRejectedValue(new ApiError(404, 'Not found'));
  open();
  expect(await screen.findByText("This server doesn't record where retired duties went yet")).toBeInTheDocument();
});

it('gives the keyboard to the list when a settled duty leaves the "Not known yet" list', async () => {
  let page = PAGE;
  vi.spyOn(adminApi, 'successors').mockImplementation(async () => page);
  vi.spyOn(adminApi, 'setSuccessor').mockImplementation(async () => {
    page = { ...PAGE, items: [], total: 0, counts: { ...PAGE.counts!, unknown: 0, dropped_by_rbi: 4 } };
    return { ...PAGE.items[0], successor: { kind: 'dropped_by_rbi', decidedBy: 'editor' } };
  });
  open();
  fireEvent.click(await kind(/^Dropped by RBI/));
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  expect(await screen.findByText('Every retired duty has a known successor')).toBeInTheDocument();
  await waitFor(() => expect(screen.getByLabelText('Retired duties')).toHaveFocus());
});
