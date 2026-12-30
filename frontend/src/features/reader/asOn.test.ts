import { expect, it } from 'vitest';
import type { Link } from '../../api/types';
import {
  amendedFromText, amendmentFromText, asOnTitle, changedByText, changedOnText, dayAsDate, deletedOnText, issuedAfterLine, nextChangeOn, noticeOnDateText, notYetLine,
  parseAsOn, quickDates, sinceLine, textFromLine, workingOutText,
} from './asOn';

const link = (l: Partial<Link>): Link => ({ relation: 'Changed by', direction: 'in', code: 'a1', type: 'Amendment', title: 'Amendment', issuedOn: '2026-01-01',
  status: 'In force', statusKind: 'IN_FORCE', ...l });

it('takes only real days from 1900 to 2100', () => {
  expect(parseAsOn('2026-03-31')).toBe('2026-03-31');
  expect(parseAsOn('2024-02-29')).toBe('2024-02-29');
  for (const bad of ['2026-02-30', '0002-03-31', '1899-12-31', '2101-01-01', '31/03/2026', '', undefined, null, '2026-3-31']) {
    expect(parseAsOn(bad)).toBeUndefined();
  }
});

it('words the banner, the busy line and a paragraph not yet in force', () => {
  expect(asOnTitle('2026-03-31')).toBe('Showing the position as on 31 Mar 2026');
  expect(workingOutText('2026-03-31')).toBe('Working out the position as on 31 Mar 2026…');
  expect(notYetLine('2026-03-31', '2027-04-01')).toBe('Not yet in force on 31 Mar 2026 (from 1 Apr 2027)');
  expect(notYetLine('2026-03-31')).toBe('Not yet in force on 31 Mar 2026');
});

it("says whether a change was in force on the date, and nothing when the server didn't say", () => {
  expect(noticeOnDateText({ inForceOnDate: true })).toBe(' · in force on that date');
  expect(noticeOnDateText({ inForceOnDate: false })).toBe(' · not yet in force on that date');
  expect(noticeOnDateText({})).toBe('');
});

it('explains a date before the document was issued', () => {
  expect(issuedAfterLine({ issuedOn: '2025-11-28' }, '2025-03-31'))
    .toBe('Issued on 28 Nov 2025, after this date, so none of it was in force on 31 Mar 2025.');
  expect(issuedAfterLine({ issuedOn: '2025-11-28' }, '2026-03-31')).toBeUndefined();
});

it('dates an amendment, or says its date is not given', () => {
  expect(amendmentFromText({ effectiveOn: '2027-04-01' })).toBe('In force from 1 Apr 2027');
  expect(amendmentFromText({})).toBe('Date not given');
});

it('finds the next change from documents that change this one, ignoring what it changes and past dates', () => {
  const today = new Date(2026, 11, 26);
  expect(nextChangeOn([
    link({ code: 'a', effectiveOn: '2026-04-29' }), link({ code: 'b', effectiveOn: '2027-04-01' }), link({ code: 'c', effectiveOn: '2027-01-01' }),
    link({ code: 'd', relation: 'Changes', effectiveOn: '2026-12-31' }), link({ code: 'e' }),
  ], today)).toBe('2027-01-01');
  expect(nextChangeOn([link({ effectiveOn: '2026-04-29' })], today)).toBeUndefined();
});

it('offers today, 31 March last year, 31 March this year once past, and the next change', () => {
  expect(quickDates(new Date(2026, 11, 26), '2027-01-01')).toEqual([
    { label: 'Today' }, { value: '2025-03-31', label: '31 Mar 2025' }, { value: '2026-03-31', label: '31 Mar 2026' },
    { value: '2027-01-01', label: '1 Jan 2027 (next change)' },
  ]);
  expect(quickDates(new Date(2027, 2, 31)).map((q) => q.label)).toEqual(['Today', '31 Mar 2026']);
});

it('reads a day as a local date', () => {
  const d = dayAsDate('2026-03-31');
  expect([d.getFullYear(), d.getMonth(), d.getDate()]).toEqual([2026, 2, 31]);
});

it('words what happened to RBI\'s text after the date shown (phase 3)', () => {
  expect(changedByText({ by: 'amendment', amendmentCode: 'nt-1', amendmentTitle: 'Second amendment' })).toBe('Second amendment');
  expect(changedByText({ by: 'amendment', amendmentCode: 'nt-1' })).toBe('nt-1');
  expect(changedByText({ by: 'import' })).toBe("a later reading of RBI's page");
  expect(changedOnText({ on: '2026-06-01' })).toBe('Changed on 1 Jun 2026 by');
  expect(changedOnText({})).toBe('Changed later by');
  expect(deletedOnText('2026-06-01')).toBe('Deleted on 1 Jun 2026');
  expect(sinceLine({ changedSince: 1 })).toBe('Since then 1 paragraph changed.');
  expect(sinceLine({ changedSince: 2, deletedSince: 1 })).toBe('Since then 2 paragraphs changed and 1 was deleted.');
  expect(sinceLine({})).toBeUndefined();
  expect(textFromLine({ date: '2020-01-01', textFrom: '2023-01-01' })).toBe("We hold RBI's text from 1 Jan 2023.");
  expect(textFromLine({ date: '2024-01-01', textFrom: '2023-01-01' })).toBeUndefined();
  expect(textFromLine({ date: '2024-01-01', textFrom: null })).toBeUndefined();
  expect(amendedFromText({ madeBy: 'amendment', validFrom: '2026-06-01' })).toBe('from 1 Jun 2026');
  expect(amendedFromText({ madeBy: 'import' })).toBeUndefined();
});
