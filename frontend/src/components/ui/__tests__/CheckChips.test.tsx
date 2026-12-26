import { fireEvent, render, screen } from '@testing-library/react';
import { CheckChips, togglePicked } from '../CheckChips';

it('adds and takes out a picked value, keeping the order picked', () => {
  expect(togglePicked(['a'], 'b')).toEqual(['a', 'b']);
  expect(togglePicked(['a', 'b'], 'a')).toEqual(['b']);
});

it('is a fieldset named by its legend and described by its help', () => {
  const onChange = vi.fn();
  render(<CheckChips legend="What you do" help="Leave out anything you're not sure of." value={['goldLoan']} onChange={onChange}
                     options={[{ value: 'goldLoan', label: 'Gold loans' }, { value: 'msme', label: 'MSME loans' }, 'Microfinance']} />);
  const group = screen.getByRole('group', { name: /What you do \(pick all that apply\)/ });
  expect(group).toHaveAccessibleDescription("Leave out anything you're not sure of.");
  expect(screen.getByLabelText('Gold loans')).toBeChecked();
  expect(screen.getByLabelText('Gold loans').closest('label')).toHaveClass('is-on');
  fireEvent.click(screen.getByLabelText('MSME loans'));
  expect(onChange).toHaveBeenLastCalledWith(['goldLoan', 'msme']);
  fireEvent.click(screen.getByLabelText('Microfinance'));
  expect(onChange).toHaveBeenLastCalledWith(['goldLoan', 'Microfinance']);
});
