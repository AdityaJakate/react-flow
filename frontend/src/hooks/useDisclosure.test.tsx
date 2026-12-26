import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { useDisclosure } from './useDisclosure';

function Demo() {
  const d = useDisclosure();
  return (
    <>
      <button type="button" {...d.triggerProps}>Open</button>
      {d.open && <div id={d.panelId}><button type="button" onClick={() => d.close()}>Done</button></div>}
    </>
  );
}

it('says whether it is open and what it controls, and sends the keyboard back on close', () => {
  render(<Demo />);
  const open = screen.getByRole('button', { name: 'Open' });
  expect(open).toHaveAttribute('aria-expanded', 'false');
  fireEvent.click(open);
  expect(open).toHaveAttribute('aria-expanded', 'true');
  expect(document.getElementById(open.getAttribute('aria-controls')!)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Done' }));
  expect(open).toHaveAttribute('aria-expanded', 'false');
  expect(open).toHaveFocus();
});
