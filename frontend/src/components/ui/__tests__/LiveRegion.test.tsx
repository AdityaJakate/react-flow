import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { LiveRegion, LiveRegionProvider, useAnnounce } from '../LiveRegion';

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

describe('LiveRegion', () => {
  it('replaces its text for each announcement, even when the words repeat, so they are read again', () => {
    const { container, rerender } = render(<LiveRegion announcement={{ id: 1, text: 'RBI feeds started' }} />);
    const region = container.querySelector('[aria-live="polite"]')!;
    const first = region.firstChild;
    rerender(<LiveRegion announcement={{ id: 2, text: 'RBI feeds started' }} />);
    expect(region).toHaveTextContent('RBI feeds started');
    expect(region.firstChild).not.toBe(first);
    expect(container.querySelector('[aria-live="polite"]')).toBe(region);
  });

  it('is empty until there is something to say', () => {
    const { container } = render(<LiveRegion />);
    expect(container.querySelector('[aria-live="polite"]')).toBeEmptyDOMElement();
  });
});
