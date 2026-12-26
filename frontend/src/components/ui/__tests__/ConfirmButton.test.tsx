import { act, fireEvent, render, screen } from '@testing-library/react';
import { CONFIRM_ARM_MS, ConfirmButton, type ConfirmButtonProps } from '../ConfirmButton';

const WARNING = 'Each document it simplifies costs API credits.';

function show(props: Partial<ConfirmButtonProps> = {}) {
  const onConfirm = vi.fn();
  const base: ConfirmButtonProps = { ask: true, blocked: false, onConfirm, warning: WARNING, confirmLabel: 'Run and spend credits', children: 'Run now' };
  const view = render(<ConfirmButton {...base} {...props} />);
  const rerender = (next: Partial<ConfirmButtonProps>) => view.rerender(<ConfirmButton {...base} {...props} {...next} />);
  return { onConfirm, rerender };
}
const trigger = () => screen.getByRole('button', { name: 'Run now' });
const confirm = () => screen.getByRole('button', { name: 'Run and spend credits' });
const wait = (ms: number) => act(() => { vi.advanceTimersByTime(ms); });

beforeEach(() => vi.useFakeTimers({ toFake: ['Date'] }));
afterEach(() => vi.useRealTimers());

describe('ConfirmButton', () => {
  it('acts on the first press when it need not ask', () => {
    const { onConfirm } = show({ ask: false });
    fireEvent.click(trigger());
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('asks first, with the warning next to a focused confirm', () => {
    const { onConfirm } = show();
    fireEvent.click(trigger());
    expect(onConfirm).not.toHaveBeenCalled();
    expect(confirm()).toHaveFocus();
    expect(confirm()).toHaveAccessibleDescription(WARNING);
  });

  it('ignores a second press that comes straight after the first, as a double click does', () => {
    const { onConfirm } = show();
    fireEvent.click(trigger());
    wait(CONFIRM_ARM_MS - 1);
    fireEvent.click(confirm());
    expect(onConfirm).not.toHaveBeenCalled();
    expect(confirm()).toBeInTheDocument();
  });

  it('stops a held key from pressing the confirm', () => {
    show();
    fireEvent.click(trigger());
    expect(fireEvent.keyDown(confirm(), { key: 'Enter', repeat: true })).toBe(false);
    expect(fireEvent.keyDown(confirm(), { key: 'Enter' })).toBe(true);
  });

  it('acts on a deliberate second press', () => {
    const { onConfirm } = show();
    fireEvent.click(trigger());
    wait(CONFIRM_ARM_MS);
    fireEvent.click(confirm());
    expect(onConfirm).toHaveBeenCalledTimes(1);
    expect(trigger()).toHaveFocus();
  });

  it('cancels with Cancel or Escape and puts focus back on the button', () => {
    const { onConfirm } = show();
    fireEvent.click(trigger());
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(trigger()).toHaveFocus();
    fireEvent.click(trigger());
    fireEvent.keyDown(confirm(), { key: 'Escape' });
    expect(trigger()).toHaveFocus();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('closes the confirm when it becomes blocked, and does nothing while blocked', () => {
    const { onConfirm, rerender } = show();
    fireEvent.click(trigger());
    rerender({ blocked: true });
    expect(screen.queryByRole('button', { name: 'Run and spend credits' })).not.toBeInTheDocument();
    expect(trigger()).toHaveAttribute('aria-disabled', 'true');
    expect(trigger()).toHaveFocus();
    fireEvent.click(trigger());
    expect(screen.queryByRole('button', { name: 'Run and spend credits' })).not.toBeInTheDocument();
    expect(onConfirm).not.toHaveBeenCalled();
  });
});
