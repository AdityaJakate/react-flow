import { expect, it } from 'vitest';
import { counterText, messageToSend, progressSteps, reportTypeLabel, validateReport } from './report';

it('needs a kind; the words are optional and at most 2,000 characters', () => {
  expect(validateReport({ message: '', contact: '' })).toEqual({ type: 'Pick what looks wrong.' });
  expect(validateReport({ type: 'other', message: '', contact: '' })).toEqual({});
  expect(validateReport({ type: 'other', message: 'x'.repeat(2001), contact: '' })).toEqual({ message: 'Keep it under 2,000 characters.' });
});

it('takes an email address or nothing as the contact', () => {
  const ok = { type: 'date_or_deadline' as const, message: '' };
  expect(validateReport({ ...ok, contact: 'me@example.com' })).toEqual({});
  expect(validateReport({ ...ok, contact: 'call me' })).toEqual({ contact: 'Enter an email address, or leave this empty.' });
});

it("sends the reader's words, opened with the kind's sentence when they are short, so an older server still takes it", () => {
  expect(messageToSend('date_or_deadline', '')).toBe('The date or deadline looks wrong.');
  expect(messageToSend('who_it_covers', ' HFCs ')).toBe('Who it covers looks wrong. HFCs');
  expect(messageToSend('missing_duty', '  Para 4 has a second duty.  ')).toBe('Para 4 has a second duty.');
});

it('names each kind, and an unknown one as not given', () => {
  expect(reportTypeLabel('meaning_changed')).toBe("The meaning changed from RBI's words");
  expect(reportTypeLabel(undefined)).toBe('Not given');
});

it('shows three steps, naming the last once the report is closed', () => {
  expect(progressSteps('received').map((s) => [s.label, s.done, s.current])).toEqual([
    ['Received', true, true], ['Being checked', false, false], ['Fixed or No change', false, false]]);
  expect(progressSteps('being_checked').map((s) => s.current)).toEqual([false, true, false]);
  expect(progressSteps('no_change').map((s) => s.label)).toEqual(['Received', 'Being checked', 'No change']);
  expect(progressSteps('fixed')[2]).toMatchObject({ label: 'Fixed', done: true, current: true, line: 'An editor changed the duty.' });
  expect(progressSteps('lost')[0].current).toBe(true);
});

it('counts in Indian grouping', () => {
  expect(counterText(120)).toBe('120 of 2,000');
  expect(counterText(1950)).toBe('1,950 of 2,000');
});
