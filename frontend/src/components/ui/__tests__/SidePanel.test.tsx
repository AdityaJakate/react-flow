import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { SidePanel } from '../SidePanel';

function Page() {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>Open it</button>
      <SidePanel open={open} title="Details" onClose={() => setOpen(false)} actions={<a href="/x">Open document</a>}>
        <p>Body</p>
      </SidePanel>
    </>
  );
}

it('keeps Tab inside while open, closes on Escape, and goes back to the opener', () => {
  render(<Page />);
  const opener = screen.getByRole('button', { name: 'Open it' });
  opener.focus();
  fireEvent.click(opener);

  const close = screen.getByRole('button', { name: 'Close' });
  const last = screen.getByRole('link', { name: 'Open document' });
  expect(close).toHaveFocus();

  last.focus();
  fireEvent.keyDown(last, { key: 'Tab' });
  expect(close).toHaveFocus();
  fireEvent.keyDown(close, { key: 'Tab', shiftKey: true });
  expect(last).toHaveFocus();

  fireEvent.keyDown(window, { key: 'Escape' });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(opener).toHaveFocus();
});
