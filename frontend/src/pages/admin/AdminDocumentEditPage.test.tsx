import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { ApiError } from '../../api/client';
import { adminApi, type DocumentDependencies, type DocumentForm } from '../../api/admin';
import { CONFIRM_ARM_MS } from '../../components/ui';
import { Link, Route, Routes } from 'react-router-dom';
import { renderPage } from '../../test/render';
import { AdminDocumentEditPage } from './AdminDocumentEditPage';
import { AdminDocumentsPage } from './AdminDocumentsPage';

const DOC: DocumentForm = { code: 'kycA1', type: 'Amendment', title: 'Amendment to KYC MD, 2025', issuedOn: '2025-06-12', summary: [], todos: [], published: true };
const DEPS: DocumentDependencies = {
  code: 'kycA1', title: 'Amendment to KYC MD, 2025',
  links: [
    { relation: 'Changes', direction: 'out', code: 'kyc', title: 'KYC Master Direction', type: 'Master Direction' },
    { relation: 'Changes', direction: 'in', code: 'cir-114', title: 'Circular on V-CIP', type: 'Circular' },
    { relation: 'Refers to', direction: 'out', code: 'pmla', title: 'PML Act', type: 'Act' },
  ],
  endedBy: { code: 'md-13204', title: 'Master Direction on KYC 2026' }, ends: [],
  removedWithIt: [
    { key: 'versions', label: 'versions', count: 3 }, { key: 'paragraphs', label: 'paragraphs', count: 120 },
    { key: 'duties', label: 'duties', count: 1 }, { key: 'reports', label: 'reader reports', count: 6 },
  ],
  unlinked: [{ key: 'penalties', label: 'penalties', count: 2 }, { key: 'inboxItems', label: 'inbox items', count: 1 }],
  keptCounts: [{ key: 'clicks', label: 'clicks counted', count: 40 }],
};

const wait = (ms: number) => act(() => { vi.advanceTimersByTime(ms); });
const open = () => renderPage(<AdminDocumentEditPage />, { path: '/admin/documents/kycA1', route: '/admin/documents/:code' });
const dialog = () => screen.findByRole('alertdialog', { name: 'Delete kycA1?' });
/** The edit page and the documents list, with a link that leaves the edit page from outside it. */
const openWithList = () => renderPage(
  <>
    <Routes>
      <Route path="/admin" element={<AdminDocumentsPage />} />
      <Route path="/admin/documents/:code" element={<AdminDocumentEditPage />} />
      <Route path="/elsewhere" element={<p>Somewhere else</p>} />
    </Routes>
    <Link to="/elsewhere">Leave</Link>
  </>,
  { path: '/admin/documents/kycA1' },
);
/** A dismissed toast stays in the DOM until its exit animation ends, which jsdom never plays; it is marked out at once. */
const closing = (el: HTMLElement) => el.closest('.Toastify__toast')?.getAttribute('data-in') === 'false';

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.spyOn(adminApi, 'document').mockResolvedValue(DOC);
  vi.spyOn(adminApi, 'dependencies').mockResolvedValue(DEPS);
  vi.spyOn(adminApi, 'aiRuns').mockResolvedValue([]);
  vi.spyOn(adminApi, 'candidates').mockResolvedValue({ added: [], changed: [], removed: [] });
});
afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); act(() => toast.dismiss()); });

it('shows what the document links to and what a delete would do', async () => {
  open();
  const card = await screen.findByRole('region', { name: 'Dependencies' });
  expect(await within(card).findByRole('link', { name: 'KYC Master Direction' })).toHaveAttribute('href', '/admin/documents/kyc');
  expect(within(card).getByText('Changed by')).toBeInTheDocument();
  expect(within(card).getByRole('link', { name: 'Circular on V-CIP' })).toBeInTheDocument();
  expect(within(card).getByText('Refers to')).toBeInTheDocument();
  expect(within(card).getByText('Ended by').nextElementSibling).toHaveTextContent('Master Direction on KYC 2026');
  expect(within(card).queryByText('Ends')).not.toBeInTheDocument();
  expect(within(card).getByText('Deleting this removes').nextElementSibling).toHaveTextContent('3 versions120 paragraphs1 duty6 reader reports');
  expect(within(card).getByText('Kept but unlinked').nextElementSibling).toHaveTextContent('2 penalties1 inbox item');
});

it('shows the AI runs and the shadow run below the dependencies', async () => {
  open();
  expect(await screen.findByText('No AI runs recorded for this document yet.')).toBeInTheDocument();
  expect(screen.getByRole('region', { name: 'AI runs' })).toBeInTheDocument();
  expect(await screen.findByText(/No shadow run is waiting for this document/)).toBeInTheDocument();
  expect(adminApi.aiRuns).toHaveBeenCalledWith('kycA1');
  expect(adminApi.candidates).toHaveBeenCalledWith('kycA1');
});

it('says when nothing links to it and nothing goes with it', async () => {
  vi.mocked(adminApi.dependencies).mockResolvedValue({ ...DEPS, links: [], endedBy: null, removedWithIt: [], unlinked: [], keptCounts: [] });
  open();
  expect(await screen.findByText('No other document links to this one, and it links to none.')).toBeInTheDocument();
  expect(screen.getByText('Deleting it removes only the document itself.')).toBeInTheDocument();
});

it('asks in a toast that lists what goes with it, then deletes, says so and goes back to the list', async () => {
  const remove = vi.spyOn(adminApi, 'remove').mockResolvedValue(undefined);
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));
  const ask = await dialog();
  expect(ask).toHaveTextContent("This can't be undone.");
  expect(ask).toHaveTextContent('Goes with it3 versions, 120 paragraphs, 1 duty, 6 reader reports');
  expect(ask).toHaveTextContent('Kept but unlinked2 penalties, 1 inbox item');
  expect(ask).toHaveTextContent('Kept40 clicks counted');
  expect(within(ask).getByRole('button', { name: 'Cancel' })).toHaveFocus();
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Delete' }));
  await waitFor(() => expect(remove).toHaveBeenCalledWith('kycA1'));
  expect(await screen.findByText('Deleted kycA1.')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent(/^\/admin$/);
});

it('deletes nothing on Cancel', async () => {
  const remove = vi.spyOn(adminApi, 'remove').mockResolvedValue(undefined);
  open();
  const button = await screen.findByRole('button', { name: 'Delete' });
  button.focus();
  fireEvent.click(button);
  fireEvent.click(within(await dialog()).getByRole('button', { name: 'Cancel' }));
  await waitFor(() => expect(button).toHaveFocus());
  expect(remove).not.toHaveBeenCalled();
  expect(screen.getByTestId('location')).toHaveTextContent('/admin/documents/kycA1');
});

it("still offers Delete when the check fails, and says why a delete didn't work", async () => {
  vi.mocked(adminApi.dependencies).mockRejectedValue(new ApiError(500, 'Boom'));
  vi.spyOn(adminApi, 'remove').mockRejectedValue(new ApiError(409, 'Another editor is changing it.'));
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));
  const ask = await dialog();
  expect(ask).toHaveTextContent("Couldn't check what goes with it.");
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Delete' }));
  expect(await screen.findByText("Couldn't delete kycA1.")).toBeInTheDocument();
  expect(screen.getByText('Another editor is changing it.')).toBeInTheDocument();
  expect(screen.getByTestId('location')).toHaveTextContent('/admin/documents/kycA1');
});

it('closes the question as a no when the page goes away, and deletes nothing', async () => {
  const remove = vi.spyOn(adminApi, 'remove').mockResolvedValue(undefined);
  openWithList();
  fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));
  const ask = await dialog();
  const confirm = within(ask).getByRole('button', { name: 'Delete' });
  fireEvent.click(screen.getByRole('link', { name: 'Leave' }));
  expect(await screen.findByText('Somewhere else')).toBeInTheDocument();
  await waitFor(() => expect(closing(ask)).toBe(true));
  wait(CONFIRM_ARM_MS);
  fireEvent.click(confirm); // the question was answered no; a late press does nothing
  await new Promise((r) => setTimeout(r, 20));
  expect(remove).not.toHaveBeenCalled();
  expect(screen.getByTestId('location')).toHaveTextContent('/elsewhere');
});

it('ignores a second press of Delete while the question is open', async () => {
  const remove = vi.spyOn(adminApi, 'remove').mockResolvedValue(undefined);
  open();
  const button = await screen.findByRole('button', { name: 'Delete' });
  fireEvent.click(button);
  const ask = await dialog();
  const checks = vi.mocked(adminApi.dependencies).mock.calls.length;
  fireEvent.click(button);
  await new Promise((r) => setTimeout(r, 20));
  expect(closing(ask)).toBe(false);
  expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
  expect(adminApi.dependencies).toHaveBeenCalledTimes(checks); // no second check either
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Delete' }));
  await waitFor(() => expect(remove).toHaveBeenCalledTimes(1));
});

it('puts focus on the documents list heading after a delete', async () => {
  vi.spyOn(adminApi, 'remove').mockResolvedValue(undefined);
  vi.spyOn(adminApi, 'documents').mockResolvedValue([]);
  openWithList();
  fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));
  const ask = await dialog();
  wait(CONFIRM_ARM_MS);
  fireEvent.click(within(ask).getByRole('button', { name: 'Delete' }));
  await waitFor(() => expect(screen.getByRole('heading', { name: 'Documents' })).toHaveFocus());
  expect(screen.getByTestId('location')).toHaveTextContent(/^\/admin$/);
});
