import { useRef } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { isTypingTarget, usePageShortcuts } from './useShortcuts';

function Page({ keys }: { keys: Record<string, () => void> }) {
  const root = useRef<HTMLDivElement>(null);
  usePageShortcuts(root, keys);
  return (
    <>
      <div ref={root}><button type="button">In page</button><input aria-label="Box" /><textarea aria-label="Area" /><select aria-label="Pick"><option>a</option></select></div>
      <button type="button">Outside</button>
    </>
  );
}

it('runs a key pressed in the page or on the body, in either case', () => {
  const a = vi.fn();
  render(<Page keys={{ a }} />);
  fireEvent.keyDown(screen.getByRole('button', { name: 'In page' }), { key: 'a' });
  fireEvent.keyDown(document.body, { key: 'A' });
  expect(a).toHaveBeenCalledTimes(2);
});

it('ignores keys while typing in a field, outside the page, with Ctrl, Alt, Meta or Shift, and held down', () => {
  const a = vi.fn();
  render(<Page keys={{ a }} />);
  for (const name of ['Box', 'Area', 'Pick']) fireEvent.keyDown(screen.getByLabelText(name), { key: 'a' });
  fireEvent.keyDown(screen.getByRole('button', { name: 'Outside' }), { key: 'a' });
  fireEvent.keyDown(document.body, { key: 'a', ctrlKey: true });
  fireEvent.keyDown(document.body, { key: 'a', metaKey: true });
  fireEvent.keyDown(document.body, { key: 'a', altKey: true });
  fireEvent.keyDown(document.body, { key: 'A', shiftKey: true });
  fireEvent.keyDown(document.body, { key: 'a', repeat: true });
  expect(a).not.toHaveBeenCalled();
});

it('stops listening once the page is gone', () => {
  const a = vi.fn();
  const { unmount } = render(<Page keys={{ a }} />);
  unmount();
  fireEvent.keyDown(document.body, { key: 'a' });
  expect(a).not.toHaveBeenCalled();
});

it('counts inputs, text areas, selects and editable text as fields', () => {
  // jsdom has no isContentEditable, so editable text is stood in for.
  const editable = Object.assign(document.createElement('div'), {});
  Object.defineProperty(editable, 'isContentEditable', { value: true });
  expect(isTypingTarget(editable)).toBe(true);
  expect(isTypingTarget(document.createElement('input'))).toBe(true);
  expect(isTypingTarget(document.createElement('button'))).toBe(false);
  expect(isTypingTarget(null)).toBe(false);
});
