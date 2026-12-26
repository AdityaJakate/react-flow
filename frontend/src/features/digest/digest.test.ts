import { expect, it } from 'vitest';
import type { EntityType } from '../../api/types';
import { answersText, emailError, outcomeOf, privacyNote } from './digest';

it('checks the shape and length of an address', () => {
  expect(emailError('name@example.com')).toBeUndefined();
  expect(emailError(' name@example.com ')).toBeUndefined();
  expect(emailError('')).toBe('Enter an email address, like name@example.com.');
  expect(emailError('name@example')).toBe('Enter an email address, like name@example.com.');
  expect(emailError(`${'a'.repeat(315)}@b.com`)).toBe('That address is too long.');
});

const nbfc = { attributeSchema: { fields: [
  { key: 'layer', label: 'Layer', type: 'select', options: ['Middle Layer'] },
  { key: 'activities', label: 'What you do', type: 'multi', options: [{ value: 'goldLoan', label: 'Gold loans' }] },
] } } as Pick<EntityType, 'attributeSchema'>;

it('puts the answers in words, in the order setup asks them', () => {
  expect(answersText({ entityType: 'NBFC', activities: ['goldLoan'], layer: 'Middle Layer' }, nbfc)).toBe('NBFC, Middle Layer, Gold loans');
  expect(answersText({ entityType: 'NBFC', layer: 'Middle Layer' })).toBe('NBFC, Middle Layer');
});

it('says exactly what is kept', () => {
  expect(privacyNote('NBFC, Middle Layer')).toBe(
    "We'll send a link to confirm. We keep only your email address and your answers (NBFC, Middle Layer). One click in any email stops them.");
});

it('reads a landing page outcome from ?status', () => {
  expect(outcomeOf('confirmed', null)).toBe('confirmed');
  expect(outcomeOf('confirmed', 'invalid')).toBe('confirmInvalid');
  expect(outcomeOf('stopped', null)).toBe('stopped');
  expect(outcomeOf('stopped', 'invalid')).toBe('stopInvalid');
});
