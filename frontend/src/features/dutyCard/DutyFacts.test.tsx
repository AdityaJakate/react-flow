import { render, screen, within } from '@testing-library/react';
import { expect, it } from 'vitest';
import { DutyFacts } from './DutyFacts';

const today = new Date(2026, 11, 28);

it('shows Who, By when, the condition in RBI words, and the date chips', () => {
  render(<DutyFacts today={today} o={{
    bearer: 'entity', functions: ['board'], due: { kind: 'event', withinDays: 14, event: 'classification', text: 'within 14 days of classification' },
    quote: 'shall report within 14 days, provided that where the amount is ₹1 crore or more, the Board is told.',
    issuedOn: '2024-07-15', inForceFrom: '2027-04-01', firstDueOn: undefined,
  }} />);
  const facts = document.querySelector('dl.duty-facts') as HTMLElement;
  expect(within(facts).getByText('Who').nextSibling).toHaveTextContent('The entity: Board');
  expect(within(facts).getByText('By when')).toBeInTheDocument();
  expect(within(facts).getByText('Unless or provided that').nextSibling).toHaveTextContent("provided that where the amount is ₹1 crore or more, the Board is told (RBI's words)");
  const dates = screen.getByRole('list', { name: 'Dates' });
  expect(within(dates).getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Issued 15 Jul 2024', 'Starts 1 Apr 2027']);
});

it('leaves out the condition and the dates when there are none, as on an older server', () => {
  render(<DutyFacts today={today} o={{ functions: [], quote: 'Every NBFC shall keep records.' }} />);
  expect(screen.queryByText('Unless or provided that')).not.toBeInTheDocument();
  expect(screen.queryByRole('list', { name: 'Dates' })).not.toBeInTheDocument();
  expect(screen.getByText('The entity')).toBeInTheDocument();
});

it("names another bearer and says the duty stays in the register while that change waits for a second check", () => {
  const { unmount } = render(<DutyFacts today={today} o={{ bearer: 'customer', functions: [], sourceTag: { kind: 'SECOND_CHECK_PENDING', secondCheckReason: 'edit' } }} />);
  const who = within(document.querySelector('dl.duty-facts') as HTMLElement).getByText('Who').nextSibling as HTMLElement;
  expect(who).toHaveTextContent('The customer');
  expect(who).toHaveTextContent('Still in the register: the change of who must do it waits for a second editor.');
  unmount();
  render(<DutyFacts today={today} o={{ bearer: 'entity', functions: [], sourceTag: { kind: 'SECOND_CHECK_PENDING' } }} />);
  expect(screen.queryByText(/Still in the register/)).not.toBeInTheDocument();
});
