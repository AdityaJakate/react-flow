import { expect, it } from 'vitest';
import { counterText, validateReport } from './report';

it('needs 10 to 2,000 characters of message', () => {
  expect(validateReport({ message: ' too short ', contact: '' })).toEqual({ message: 'Write at least 10 characters.' });
  expect(validateReport({ message: 'x'.repeat(2001), contact: '' })).toEqual({ message: 'Keep it under 2,000 characters.' });
  expect(validateReport({ message: 'The date in para 4 is wrong.', contact: '' })).toEqual({});
});

it('takes an email address or nothing as the contact', () => {
  const message = 'The date in para 4 is wrong.';
  expect(validateReport({ message, contact: 'me@example.com' })).toEqual({});
  expect(validateReport({ message, contact: 'call me' })).toEqual({ contact: 'Enter an email address, or leave this empty.' });
});

it('counts in Indian grouping', () => {
  expect(counterText(120)).toBe('120 of 2,000');
  expect(counterText(1950)).toBe('1,950 of 2,000');
});
