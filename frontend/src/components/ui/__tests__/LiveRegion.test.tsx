import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { LiveRegionProvider, useAnnounce } from '../LiveRegion';

function Saver() {
  const announce = useAnnounce();
  return <button type="button" onClick={() => announce('Saved')}>Save</button>;
}

it('says success messages in one polite region, again when repeated', () => {
  render(<LiveRegionProvider><Saver /></LiveRegionProvider>);
  const region = screen.getByTestId('live-region');
  expect(region).toHaveAttribute('aria-live', 'polite');
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  const first = region.firstElementChild;
  expect(region).toHaveTextContent('Saved');
  fireEvent.click(screen.getByRole('button', { name: 'Save' }));
  // A new node, so a screen reader reads it again.
  expect(region.firstElementChild).not.toBe(first);
});

it('does nothing outside a provider', () => {
  render(<Saver />);
  expect(() => fireEvent.click(screen.getByRole('button', { name: 'Save' }))).not.toThrow();
});
