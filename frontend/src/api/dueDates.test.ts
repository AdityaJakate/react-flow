import { addDays, dueDateOf, dueWindowOf, inDaysText, isUndated, isoDay, nextDueOn } from './format';
import type { DueFrequency, DueRule } from './types';

const today = new Date(2026, 11, 26); // 26 Dec 2026, local time
const rec = (frequency: DueFrequency, text: string, extra: Partial<DueRule> = {}): DueRule => ({ kind: 'recurring', frequency, text, event: text, ...extra });

describe('nextDueOn', () => {
  // Wordings taken from the register.
  it.each<[string, DueRule, string | undefined]>([
    ['monthly, by the 7th', rec('monthly', 'Monthly, by the 7th'), '2027-01-07'],
    ['monthly, later this month', rec('monthly', 'Monthly, by the 28th'), '2026-12-28'],
    ['monthly, today counts', rec('monthly', 'by the 26th'), '2026-12-26'],
    ['monthly, of each month', rec('monthly', '5th of each month'), '2027-01-05'],
    ['monthly, before the day', rec('monthly', 'Before the 20th of each month'), '2027-01-19'],
    ['monthly, the 31st in a short month', rec('monthly', 'by the 31st'), '2026-12-31'],
    ['quarterly, month after each quarter', rec('quarterly', 'By the 15th of the month after each quarter'), '2027-01-15'],
    ['quarterly, short form', rec('quarterly', 'By the 15th after each quarter'), '2027-01-15'],
    ['quarterly, day after each quarter', rec('quarterly', 'Branch updates by the 10th day after each quarter'), '2027-01-10'],
    ['half-yearly, after each half', rec('half_yearly', 'By the 15th of the month after each half-year'), '2027-04-15'],
    ['annual, month and day', rec('annual', 'By September 30 each year'), '2027-09-30'],
    ['annual, day of month', rec('annual', 'by the 30th of June'), '2027-06-30'],
    ['annual, before', rec('annual', 'Before July 31 each year'), '2027-07-30'],
    ['annual, starts later', rec('annual', 'June 30 each year', { effectiveFrom: '2027-07-01' }), '2028-06-30'],
    ['monthly, starts later', rec('monthly', 'by the 7th', { effectiveFrom: '2027-03-10' }), '2027-04-07'],
    ['half-yearly, two named dates', rec('half_yearly', 'June 15 and December 15'), '2027-06-15'],
    ['half-yearly, two named dates, one soon', rec('half_yearly', 'April 30 and October 31'), '2027-04-30'],
    ['quarterly, four named dates', rec('quarterly', '15 July, 15 October, 15 January, 15 April'), '2027-01-15'],
    ['quarterly, following month', rec('quarterly', 'Quarterly, by the 7th of the following month'), '2027-01-07'],
  ])('%s', (_, rule, expected) => {
    expect(nextDueOn(rule, today)).toBe(expected);
  });

  it.each<[string, DueRule]>([
    ['several days', rec('monthly', '9th, 16th, 23rd and last day of each month')],
    ['working days', rec('monthly', 'Monthly, within 7 working days')],
    ['first days', rec('monthly', 'First 10 working days of each month')],
    ['a figure date', rec('annual', 'Every year, as on March 31')],
    ['after a date', rec('annual', 'Each year after March 31')],
    ['figure dates twice a year', rec('half_yearly', 'Half-yearly, as on March 31 and September 30')],
    ['two dates for a yearly duty', rec('annual', 'March 31 and September 30')],
    ['a month and year, not a date', rec('quarterly', 'Quarter ending March 2026')],
    ['two days a month', rec('monthly', 'On the 15th and last day of each month')],
    ['days after a quarter, not a day', rec('quarterly', '15 days after each quarter')],
    ['quarterly with no month named', rec('quarterly', 'Quarterly, by the 15th')],
    ['half-yearly with no half named', rec('half_yearly', 'Half-yearly, by the 15th')],
    ['monthly naming a quarter', rec('monthly', 'by the 15th of each quarter')],
    ['weekly', rec('weekly', 'by the 7th')],
    ['no day', rec('quarterly', 'Quarterly')],
    ['not repeating', { kind: 'fixed', dueOn: '2027-01-07' }],
    ['no frequency', { kind: 'recurring', text: 'by the 7th' }],
  ])('leaves it undated: %s', (_, rule) => {
    expect(nextDueOn(rule, today)).toBeUndefined();
  });
});

describe('dueDateOf and dueWindowOf', () => {
  it('uses the fixed date, or the next date of a repeating duty', () => {
    expect(dueDateOf({ kind: 'fixed', dueOn: '2027-01-10' }, today)).toBe('2027-01-10');
    expect(dueDateOf(rec('monthly', 'by the 7th'), today)).toBe('2027-01-07');
    expect(dueDateOf({ kind: 'ongoing' }, today)).toBeUndefined();
  });

  it('puts today to day 30 in the first window and day 31 to 90 in the second', () => {
    expect(dueWindowOf('2026-12-26', today)).toBe('30');
    expect(dueWindowOf('2027-01-25', today)).toBe('30');
    expect(dueWindowOf('2027-01-26', today)).toBe('31-90');
    expect(dueWindowOf('2027-03-26', today)).toBe('31-90');
    expect(dueWindowOf('2027-03-27', today)).toBeUndefined();
    expect(dueWindowOf('2026-12-25', today)).toBeUndefined();
    expect(dueWindowOf(undefined, today)).toBeUndefined();
  });

  it('counts a fixed rule without its date as undated', () => {
    expect(isUndated({ kind: 'fixed' })).toBe(true);
    expect(isUndated({ kind: 'undated' })).toBe(true);
    expect(isUndated({ kind: 'recurring', frequency: 'monthly' })).toBe(false);
  });
});

it('works with plain dates across months and years', () => {
  expect(isoDay(today)).toBe('2026-12-26');
  expect(addDays('2026-12-26', 6)).toBe('2027-01-01');
  expect(addDays('2026-03-01', -1)).toBe('2026-02-28');
  expect([0, 1, 12].map(inDaysText)).toEqual(['today', 'tomorrow', 'in 12 days']);
});
