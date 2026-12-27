import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { toast } from 'react-toastify';
import { CONFIRM_ARM_MS } from '../ConfirmButton';
import { Toaster, confirmToast, notify } from '../toast';

const wait = (ms: number) => act(() => { vi.advanceTimersByTime(ms); });
/** A dismissed toast stays in the DOM until its exit animation ends, which jsdom never plays; it is marked out at once. */
const closing = (el: HTMLElement) => el.closest('.Toastify__toast')?.getAttribute('data-in') === 'false';

let view: ReturnType<typeof render>;
beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  view = render(<><button type="button">Delete</button><Toaster /></>);
});
afterEach(() => { act(() => toast.dismiss()); vi.useRealTimers(); });

it('says a success politely and an error out loud, each with a close button', async () => {
  act(() => { notify.success('Report marked done.'); });
  const ok = await screen.findByRole('status');
  expect(ok).toHaveTextContent('Report marked done.');
  act(() => { notify.error("Couldn't delete kycA1.", 'The server said no.'); });
  const bad = await screen.findByRole('alert');
  expect(bad).toHaveTextContent("Couldn't delete kycA1.The server said no.");
  expect(screen.getAllByRole('button', { name: 'Close' }).length).toBeGreaterThanOrEqual(2);
});

it('asks in a toast, starts on Cancel, and resolves true only after the confirm arms', async () => {
  const opener = screen.getByRole('button', { name: 'Delete' });
  opener.focus();
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', body: "This can't be undone.", confirmLabel: 'Delete', danger: true }); });
  const dialog = await screen.findByRole('alertdialog', { name: 'Delete kycA1?' });
  expect(dialog).toHaveAccessibleDescription("This can't be undone.");
  expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
  const confirm = screen.getAllByRole('button', { name: 'Delete' }).find((b) => dialog.contains(b))!;
  fireEvent.click(confirm); // too soon: ignored
  wait(CONFIRM_ARM_MS);
  fireEvent.click(confirm);
  await expect(answer).resolves.toBe(true);
  expect(opener).toHaveFocus();
});

it.each([
  ['Cancel', () => fireEvent.click(screen.getByRole('button', { name: 'Cancel' }))],
  ['Escape', () => fireEvent.keyDown(screen.getByRole('button', { name: 'Cancel' }), { key: 'Escape' })],
  ['the close button', () => fireEvent.click(screen.getByRole('button', { name: 'Close' }))],
])('resolves false on %s', async (_, press) => {
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Delete' }); });
  await screen.findByRole('alertdialog');
  press();
  await expect(answer).resolves.toBe(false);
});

it('cancels the open confirm when a new one opens', async () => {
  let first: Promise<boolean> | undefined;
  act(() => { first = confirmToast({ title: 'First?', confirmLabel: 'Yes' }); });
  await screen.findByRole('alertdialog', { name: 'First?' });
  act(() => { void confirmToast({ title: 'Second?', confirmLabel: 'Yes' }); });
  await expect(first).resolves.toBe(false);
  expect(await screen.findByRole('alertdialog', { name: 'Second?' })).toBeInTheDocument();
});

it('closes as a no when its signal aborts, as when the page that asked goes away', async () => {
  const controller = new AbortController();
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Delete', signal: controller.signal }); });
  const dialog = await screen.findByRole('alertdialog');
  act(() => controller.abort());
  await expect(answer).resolves.toBe(false);
  await waitFor(() => expect(closing(dialog)).toBe(true));
});

it('does not ask at all with a signal that already aborted', async () => {
  const controller = new AbortController();
  controller.abort();
  await expect(confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Delete', signal: controller.signal })).resolves.toBe(false);
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
});

it('answers no, once, when the toast goes away without an answer', async () => {
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Delete' }); });
  await screen.findByRole('alertdialog');
  const settled = vi.fn();
  void answer!.then(settled);
  view.unmount();
  await expect(answer).resolves.toBe(false);
  expect(settled).toHaveBeenCalledTimes(1);
});

it('cancels on Escape even when focus has left the toast', async () => {
  const outside = screen.getByRole('button', { name: 'Delete' });
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Delete' }); });
  await screen.findByRole('alertdialog');
  outside.focus();
  fireEvent.keyDown(outside, { key: 'Escape' });
  await expect(answer).resolves.toBe(false);
});

it('ignores a held key on the confirm button', async () => {
  act(() => { void confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Yes, delete' }); });
  const confirm = await screen.findByRole('button', { name: 'Yes, delete' });
  expect(fireEvent.keyDown(confirm, { key: 'Enter', repeat: true })).toBe(false); // default prevented
  expect(fireEvent.keyDown(confirm, { key: 'Enter' })).toBe(true);
  expect(screen.getByRole('alertdialog')).toBeInTheDocument();
});

it('puts focus back where it was after Cancel', async () => {
  const opener = screen.getByRole('button', { name: 'Delete' });
  opener.focus();
  let answer: Promise<boolean> | undefined;
  act(() => { answer = confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Yes, delete' }); });
  expect(await screen.findByRole('button', { name: 'Cancel' })).toHaveFocus();
  fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  await expect(answer).resolves.toBe(false);
  expect(opener).toHaveFocus();
});

it('makes room by closing success toasts, and leaves an error open', async () => {
  act(() => { notify.error("Couldn't save."); notify.success('Saved.'); });
  await screen.findByText('Saved.');
  act(() => { void confirmToast({ title: 'Delete kycA1?', confirmLabel: 'Yes, delete' }); });
  await screen.findByRole('alertdialog');
  await waitFor(() => expect(closing(screen.getByText('Saved.'))).toBe(true));
  expect(closing(screen.getByText("Couldn't save."))).toBe(false);
});
