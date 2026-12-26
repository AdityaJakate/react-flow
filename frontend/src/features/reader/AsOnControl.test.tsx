import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { AsOnControl } from './AsOnControl';
import { quickDates } from './asOn';

const today = new Date(2026, 11, 26);
const quick = quickDates(today, '2027-01-01');

it('shows today by default, with Today pressed', () => {
  render(<AsOnControl onChange={vi.fn()} quick={quick} today={today} />);
  expect(screen.getByLabelText('Text as on')).toHaveValue('2026-12-26');
  const group = screen.getByRole('group', { name: 'Quick dates' });
  expect(group).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Today' })).toHaveAttribute('aria-pressed', 'true');
  expect(screen.getByRole('button', { name: '1 Jan 2027 (next change)' })).toHaveAttribute('aria-pressed', 'false');
});

it('takes a whole date as it is typed and a quick pick on a press', () => {
  const onChange = vi.fn();
  render(<AsOnControl value="2026-03-31" onChange={onChange} quick={quick} today={today} />);
  expect(screen.getByRole('button', { name: '31 Mar 2026' })).toHaveAttribute('aria-pressed', 'true');
  fireEvent.change(screen.getByLabelText('Text as on'), { target: { value: '2025-03-31' } });
  expect(onChange).toHaveBeenLastCalledWith('2025-03-31');
  fireEvent.click(screen.getByRole('button', { name: 'Today' }));
  expect(onChange).toHaveBeenLastCalledWith(undefined);
});

it('drops a date it cannot use when the field is left, with a field error', () => {
  const onChange = vi.fn();
  render(<AsOnControl value="2026-03-31" onChange={onChange} quick={quick} today={today} />);
  const field = screen.getByLabelText('Text as on');
  fireEvent.change(field, { target: { value: '1800-01-01' } });
  fireEvent.blur(field);
  expect(onChange).not.toHaveBeenCalled();
  expect(field).toHaveAttribute('aria-invalid', 'true');
  expect(field).toHaveAccessibleDescription('Enter a full date, like 31/03/2026.');
  expect(field).toHaveValue('2026-03-31');
});

it('goes back to today when the field is emptied', () => {
  const onChange = vi.fn();
  render(<AsOnControl value="2026-03-31" onChange={onChange} quick={quick} today={today} />);
  const field = screen.getByLabelText('Text as on');
  fireEvent.change(field, { target: { value: '' } });
  fireEvent.blur(field);
  expect(onChange).toHaveBeenLastCalledWith(undefined);
});
