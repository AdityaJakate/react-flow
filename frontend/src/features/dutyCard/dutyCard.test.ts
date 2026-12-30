import { expect, it } from 'vitest';
import { bearerText, conditionOf, dateChips, isAhead, isOthersDuty, othersDutyPending } from './dutyCard';

it('names who must do it, a missing bearer being the entity', () => {
  expect(bearerText(undefined)).toBe('The entity');
  expect(bearerText('rbi')).toBe('RBI');
  expect(bearerText('auditor')).toBe('The auditor');
  expect(bearerText('regulator_x')).toBe('regulator_x');
  expect(isOthersDuty(undefined)).toBe(false);
  expect(isOthersDuty('entity')).toBe(false);
  expect(isOthersDuty('customer')).toBe(true);
});

it("knows a duty moved to another bearer that stays in the register while the change waits for a second check", () => {
  expect(othersDutyPending({ bearer: 'customer', sourceTag: { kind: 'SECOND_CHECK_PENDING' } })).toBe(true);
  expect(othersDutyPending({ bearer: 'rbi', sourceTag: 'SECOND_CHECK_PENDING' })).toBe(true);
  expect(othersDutyPending({ bearer: 'entity', sourceTag: { kind: 'SECOND_CHECK_PENDING' } })).toBe(false);
  expect(othersDutyPending({ bearer: 'customer', sourceTag: { kind: 'REVIEWED' } })).toBe(false);
  expect(othersDutyPending({ sourceTag: { kind: 'SECOND_CHECK_PENDING' } })).toBe(false);
});

it("finds RBI's own condition in the quote, to the end of its sentence", () => {
  const quote = 'The entity shall report the fraud within 14 days, provided that where the amount is not less than ₹1 crore, the report shall also go to the Board. Records shall be kept.';
  expect(conditionOf(quote)).toBe('provided that where the amount is not less than ₹1 crore, the report shall also go to the Board');
  expect(conditionOf('No NBFC shall lend unless the Board approves it; the policy shall say so.')).toBe('unless the Board approves it');
  expect(conditionOf('Subject to para 5.2 of these Directions, banks may lend.')).toBe('Subject to para 5.2 of these Directions, banks may lend');
  expect(conditionOf('Every NBFC shall keep records.')).toBeUndefined();
  expect(conditionOf(undefined)).toBeUndefined();
});

it('lists the three dates it knows, saying Starts while the day is ahead', () => {
  const today = new Date(2026, 11, 28);
  expect(dateChips({ issuedOn: '2024-07-15', inForceFrom: '2024-07-15', firstDueOn: '2027-01-11' }, undefined, today).map((c) => c.text))
    .toEqual(['Issued 15 Jul 2024', 'In force from 15 Jul 2024', 'First due 11 Jan 2027']);
  expect(dateChips({ inForceFrom: '2027-04-01' }, '2026-12-20', today).map((c) => c.text)).toEqual(['Issued 20 Dec 2026', 'Starts 1 Apr 2027']);
  // An older server sends none of them: only the document's issue date, if the page has it.
  expect(dateChips({}, undefined, today)).toEqual([]);
  expect(isAhead('2026-12-28', today)).toBe(false);
  expect(isAhead('2026-12-29', today)).toBe(true);
});
