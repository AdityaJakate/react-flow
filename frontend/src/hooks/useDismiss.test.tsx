import { useRef } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { useDismiss } from './useDismiss';

function Demo({ open, onDismiss }: { open: boolean; onDismiss: (how: 'escape' | 'outside') => void }) {
  const ref = useRef<HTMLDivElement>(null);
  useDismiss(ref, open, onDismiss);
  return <><div ref={ref}><button type="button">Inside</button></div><button type="button">Outside</button></>;
}

it('closes on Escape and on a press outside, but not inside', () => {
  const onDismiss = vi.fn();
  render(<Demo open onDismiss={onDismiss} />);
  fireEvent.mouseDown(screen.getByRole('button', { name: 'Inside' }));
  expect(onDismiss).not.toHaveBeenCalled();
  fireEvent.mouseDown(screen.getByRole('button', { name: 'Outside' }));
  expect(onDismiss).toHaveBeenLastCalledWith('outside');
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(onDismiss).toHaveBeenLastCalledWith('escape');
});

it('does nothing while closed', () => {
  const onDismiss = vi.fn();
  render(<Demo open={false} onDismiss={onDismiss} />);
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(onDismiss).not.toHaveBeenCalled();
});
