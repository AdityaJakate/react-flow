import { render, screen } from '@testing-library/react';
import { DueLabel } from '../DueLabel';

const today = new Date(2026, 11, 26);

it('marks a date in the next 30 days as due soon', () => {
  render(<DueLabel rule={{ kind: 'fixed', dueOn: '2027-01-10' }} today={today} />);
  const badge = screen.getByText(/Due 10 Jan 2027/);
  expect(badge).toHaveClass('badge-amber');
  expect(badge).toHaveTextContent('Due 10 Jan 2027 (due soon)');
});

it('shows a later date as plain text', () => {
  render(<DueLabel rule={{ kind: 'fixed', dueOn: '2027-03-31' }} today={today} />);
  expect(screen.getByText('Due 31 Mar 2027')).not.toHaveClass('badge');
});

it('says which paragraph to check for an undated duty, never "Ongoing"', () => {
  render(<DueLabel rule={{ kind: 'undated', para: '12' }} today={today} />);
  expect(screen.getByText('Undated: check para 12')).toHaveClass('badge', 'badge-dashed');
  expect(screen.queryByText(/Ongoing/)).not.toBeInTheDocument();
});

it('adds the date figures are measured at', () => {
  render(<DueLabel rule={{ kind: 'recurring', frequency: 'annual', referenceDate: '31 March' }} today={today} />);
  expect(screen.getByText('Every year')).toBeInTheDocument();
  expect(screen.getByText('Figures as on 31 March')).toBeInTheDocument();
});

it("uses the server's words for the rule when it sends them", () => {
  render(<DueLabel rule={{ kind: 'recurring', frequency: 'quarterly' }} words="Every quarter, by the 15th of the month after each quarter" today={today} />);
  expect(screen.getByText('Every quarter, by the 15th of the month after each quarter')).toBeInTheDocument();
});
