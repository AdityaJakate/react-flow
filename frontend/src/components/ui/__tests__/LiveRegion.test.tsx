import { render } from '@testing-library/react';
import { LiveRegion } from '../LiveRegion';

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
