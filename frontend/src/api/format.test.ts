import { describe, expect, it } from 'vitest';
import { dueRuleOf, dueSortKey, dueText, firstPara, fmtDateTime, fmtDuration, fmtFromNow, fmtInstant, fmtTime, isDueSoon, readableAddress, referenceText, whereCited, whereCitedTitle } from './format';
import type { DueRule } from './types';

const today = new Date(2026, 11, 26); // 26 Dec 2026, local time

describe('dueText', () => {
  it.each<[string, DueRule, string]>([
    ['fixed', { kind: 'fixed', dueOn: '2027-03-31' }, 'Due 31 Mar 2027'],
    ['fixed, today', { kind: 'fixed', dueOn: '2026-12-26' }, 'Due 26 Dec 2026'],
    ['fixed, passed', { kind: 'fixed', dueOn: '2026-03-31' }, 'Date passed: 31 Mar 2026'],
    ['fixed without a date', { kind: 'fixed', para: '4' }, 'Undated: check para 4'],
    ['recurring', { kind: 'recurring', frequency: 'quarterly', text: 'Quarterly' }, 'Every quarter'],
    ['recurring, half-yearly', { kind: 'recurring', frequency: 'half_yearly' }, 'Every six months'],
    ['recurring, annual', { kind: 'recurring', frequency: 'annual' }, 'Every year'],
    ['recurring with a day', { kind: 'recurring', frequency: 'monthly', event: 'by the 10th', text: 'Monthly, by the 10th' }, 'Every month, by the 10th'],
    ['recurring, wording only', { kind: 'recurring', frequency: 'weekly', event: 'Every Friday', text: 'Every Friday' }, 'Every Friday'],
    ['recurring, no frequency', { kind: 'recurring', event: 'once in three years', text: 'once in three years' }, 'Once in three years'],
    ['recurring, starts later', { kind: 'recurring', frequency: 'monthly', effectiveFrom: '2027-04-01' }, 'Every month, from 1 Apr 2027'],
    ['recurring, started already', { kind: 'recurring', frequency: 'monthly', effectiveFrom: '2026-04-01' }, 'Every month'],
    ['event, days', { kind: 'event', withinDays: 14, event: 'the transfer' }, 'Within 14 days of the transfer'],
    ['event, days only', { kind: 'event', withinDays: 30 }, 'Within 30 days'],
    ['event, one day', { kind: 'event', withinDays: 1 }, 'Within 1 day'],
    ['event, text only', { kind: 'event', event: 'at sanction' }, 'At sanction'],
    ['ongoing', { kind: 'ongoing' }, 'Ongoing'],
    ['ongoing from', { kind: 'ongoing', effectiveFrom: '2026-04-01' }, 'Ongoing from 1 Apr 2026'],
    ['takes effect later', { kind: 'takes_effect', effectiveFrom: '2027-04-01' }, 'Takes effect 1 Apr 2027'],
    ['took effect', { kind: 'takes_effect', effectiveFrom: '2025-11-28' }, 'In effect from 28 Nov 2025'],
    ['undated with para', { kind: 'undated', para: '12' }, 'Undated: check para 12'],
    ['undated', { kind: 'undated' }, 'Undated: check the text'],
  ])('%s', (_name, rule, text) => {
    expect(dueText(rule, today)).toBe(text);
  });
});

it('says what date figures are measured at', () => {
  expect(referenceText({ kind: 'recurring', frequency: 'annual', referenceDate: '31 March' })).toBe('Figures as on 31 March');
  expect(referenceText({ kind: 'ongoing' })).toBeUndefined();
});

it('flags fixed dates in the next 30 days only', () => {
  expect(isDueSoon({ kind: 'fixed', dueOn: '2027-01-10' }, today)).toBe(true);
  expect(isDueSoon({ kind: 'fixed', dueOn: '2027-03-31' }, today)).toBe(false);
  expect(isDueSoon({ kind: 'fixed', dueOn: '2026-12-01' }, today)).toBe(false);
  expect(isDueSoon({ kind: 'recurring', frequency: 'daily' }, today)).toBe(false);
});

describe('dueSortKey', () => {
  it('puts fixed dates first, then repeating, events, ongoing, and undated last', () => {
    const rules: DueRule[] = [
      { kind: 'undated', para: '3' },
      { kind: 'ongoing' },
      { kind: 'event', event: 'At sanction' },
      { kind: 'recurring', frequency: 'annual' },
      { kind: 'fixed', dueOn: '2027-06-30' },
      { kind: 'event', withinDays: 7 },
      { kind: 'recurring', frequency: 'daily' },
      { kind: 'fixed', dueOn: '2027-01-15' },
      { kind: 'takes_effect', effectiveFrom: '2027-04-01' },
      { kind: 'fixed' },
    ];
    const sorted = [...rules].sort((a, b) => dueSortKey(a).localeCompare(dueSortKey(b))).map((r) => dueText(r, today));
    expect(sorted).toEqual([
      'Due 15 Jan 2027', 'Due 30 Jun 2027',
      'Every day', 'Every year',
      'Within 7 days', 'At sanction',
      'Ongoing',
      'Takes effect 1 Apr 2027',
      'Undated: check para 3', 'Undated: check the text',
    ]);
  });
});

it('builds a rule from the older fields when the server sent none', () => {
  expect(dueRuleOf({ dueOn: '2027-01-01', para: '5, 6' })).toEqual({ kind: 'fixed', dueOn: '2027-01-01', para: '5' });
  expect(dueRuleOf({ para: 'Ch IIIA' })).toEqual({ kind: 'undated', para: 'Ch IIIA' });
  const due: DueRule = { kind: 'ongoing' };
  expect(dueRuleOf({ due, dueOn: '2027-01-01' })).toBe(due);
});

it('reads the first cited paragraph', () => {
  expect(firstPara('12, 14')).toBe('12');
  expect(firstPara(' ')).toBeUndefined();
  expect(firstPara(undefined)).toBeUndefined();
});

it('shows a server instant as a date', () => {
  expect(fmtInstant('2026-12-20T06:30:00Z')).toMatch(/^2[01] Dec 2026$/);
  expect(fmtInstant(undefined)).toBe('');
});

// Built from local parts, so the tests pass in any time zone.
const at = (h: number, m: number, day = 26) => new Date(2026, 11, day, h, m).toISOString();

describe('fmtDateTime', () => {
  it('shows the local date and time', () => {
    expect(fmtDateTime(at(7, 30))).toBe('26 Dec 2026, 07:30');
  });
  it('leaves out the year when asked', () => {
    expect(fmtDateTime(at(13, 5), { year: false })).toBe('26 Dec, 13:05');
  });
  it('is empty without a time', () => {
    expect(fmtDateTime(undefined)).toBe('');
    expect(fmtTime(undefined)).toBe('');
  });
});

describe('fmtFromNow', () => {
  const now = new Date(at(9, 30));
  it('says how far ahead', () => {
    expect(fmtFromNow(at(13, 30), now)).toBe('in 4 hours');
    expect(fmtFromNow(at(10, 30), now)).toBe('in 1 hour');
    expect(fmtFromNow(at(9, 35), now)).toBe('in 5 minutes');
    expect(fmtFromNow(at(9, 30, 28), now)).toBe('in 2 days');
  });
  it('says how long ago', () => {
    expect(fmtFromNow(at(9, 29), now)).toBe('1 minute ago');
    expect(fmtFromNow(at(7, 30), now)).toBe('2 hours ago');
  });
  it('has words for under a minute', () => {
    expect(fmtFromNow(new Date(now.getTime() + 20_000).toISOString(), now)).toBe('in under a minute');
    expect(fmtFromNow(new Date(now.getTime() - 20_000).toISOString(), now)).toBe('just now');
  });
});

describe('fmtDuration', () => {
  it('uses seconds, minutes and hours', () => {
    expect(fmtDuration(400)).toBe('under 1 sec');
    expect(fmtDuration(12_000)).toBe('12 sec');
    expect(fmtDuration(185_000)).toBe('3 min 5 sec');
    expect(fmtDuration(120_000)).toBe('2 min');
    expect(fmtDuration(3_840_000)).toBe('1 hr 4 min');
    expect(fmtDuration(7_200_000)).toBe('2 hr');
  });
});

describe('clause addresses (phase 3)', () => {
  it('shows a chapter or annex address in reader form and keeps the rest', () => {
    expect(readableAddress('IV/2(1)(b)')).toBe('Ch IV, 2(1)(b)');
    expect(readableAddress('Annex II/3')).toBe('Annex II, 3');
    expect(readableAddress('Ch IV, 2(1)(b)')).toBe('Ch IV, 2(1)(b)');
    expect(readableAddress('5.1 proviso')).toBe('5.1 proviso');
    expect(readableAddress(' ')).toBeUndefined();
  });
  it('keeps the reader-form addresses the server sends, formatting each once', () => {
    for (const [sent, mid, title] of [
      ['Para 5(2)(b)', 'para 5(2)(b)', 'Para 5(2)(b)'],
      ['Ch IV, 2(1)(b)', 'Ch IV, 2(1)(b)', 'Ch IV, 2(1)(b)'],
      ['Para 5.1 proviso', 'para 5.1 proviso', 'Para 5.1 proviso'],
      ['Para 7 Explanation 1', 'para 7 Explanation 1', 'Para 7 Explanation 1'],
      ['Annex I, 3', 'Annex I, 3', 'Annex I, 3'],
      ['Annex I', 'Annex I', 'Annex I'],
      ['Appendix A, 2', 'Appendix A, 2', 'Appendix A, 2'],
      ['Para 3(1)(ii) footnote', 'para 3(1)(ii) footnote', 'Para 3(1)(ii) footnote'],
    ]) {
      expect(readableAddress(sent)).toBe(sent);
      expect(whereCited(sent, 'IV/2')).toBe(mid);
      expect(whereCitedTitle(sent)).toBe(title);
      expect(whereCited(whereCitedTitle(sent))).toBe(mid);
    }
  });
  it('words where a duty is cited, from its address or its paragraph', () => {
    expect(whereCited('IV/2(1)(b)', '2')).toBe('Ch IV, 2(1)(b)');
    expect(whereCited('5.1 proviso')).toBe('para 5.1 proviso');
    expect(whereCited('7 Explanation 1')).toBe('para 7 Explanation 1');
    expect(whereCited('Para 5.2(b)')).toBe('para 5.2(b)');
    expect(whereCited(undefined, '12')).toBe('para 12');
    expect(whereCited(undefined, undefined)).toBeUndefined();
    expect(whereCitedTitle('5.1 proviso')).toBe('Para 5.1 proviso');
    expect(whereCitedTitle('IV/2(1)(b)')).toBe('Ch IV, 2(1)(b)');
  });
});
