import { expect, it } from 'vitest';
import { obligation } from '../../test/fixtures';
import { countLine, dueBucket, hasFilters, matchesFilters, readFilters } from './filters';

const today = new Date(2026, 11, 26);
const read = (q: string) => { const p = new URLSearchParams(q); return readFilters((k) => p.get(k) ?? undefined); };

it('reads the filters from the address and ignores values it does not know', () => {
  expect(read('due=30&type=return&who=cco&penalised=1')).toEqual({ due: '30', type: 'return', who: 'cco', penalised: true });
  expect(read('due=soon&type=licence&who=ceo&penalised=yes')).toEqual({ due: undefined, type: undefined, who: undefined, penalised: false });
  expect(hasFilters(read(''))).toBe(false);
  expect(hasFilters(read('penalised=1'))).toBe(true);
});

it('puts each duty in its due window, counting the exact next date of a repeating duty', () => {
  expect(dueBucket(obligation({ due: { kind: 'fixed', dueOn: '2027-01-10' } }), today)).toBe('30');
  expect(dueBucket(obligation({ due: { kind: 'fixed', dueOn: '2027-03-01' } }), today)).toBe('31-90');
  expect(dueBucket(obligation({ due: { kind: 'recurring', frequency: 'monthly', text: 'Monthly, by the 7th' } }), today)).toBe('30');
  expect(dueBucket(obligation({ due: { kind: 'recurring', frequency: 'quarterly', text: 'Quarterly' } }), today)).toBeUndefined();
  expect(dueBucket(obligation({ due: { kind: 'undated', para: '4' } }), today)).toBe('undated');
  expect(dueBucket(obligation({ dueOn: undefined, due: undefined }), today)).toBe('undated');
  expect(dueBucket(obligation({ due: { kind: 'fixed', dueOn: '2027-12-31' } }), today)).toBeUndefined();
});

it('matches every filter that is set', () => {
  const o = obligation({ dutyType: 'return', functions: ['cco', 'board'], penalisedTheme: true });
  expect(matchesFilters(o, read('type=return&who=cco&penalised=1'), undefined)).toBe(true);
  expect(matchesFilters(o, read('type=policy'), undefined)).toBe(false);
  expect(matchesFilters(o, read('who=acb'), undefined)).toBe(false);
  expect(matchesFilters(o, read('due=30'), '31-90')).toBe(false);
  expect(matchesFilters(o, read('due=30'), '30')).toBe(true);
  expect(matchesFilters(obligation({ penalisedTheme: false }), read('penalised=1'), undefined)).toBe(false);
});

it('says how many are shown out of how many', () => {
  expect(countLine(12, 340)).toBe('12 of 340 obligations');
  expect(countLine(19000, 19000)).toBe('19,000 obligations');
  expect(countLine(1, 1)).toBe('1 obligation');
});
