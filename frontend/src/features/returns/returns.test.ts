import { expect, it } from 'vitest';
import { calendarCount, calendarLine, checkedLine, dutiesShown, dutyLink, footnoteText, returnsCalendarFilename, returnsSubtitle } from './returns';

const duty = (code: string) => ({ code, title: `Duty ${code}`, documentCode: 'md 1', documentTitle: 'KYC' });

it('names the entity type in the subtitle, or every group', () => {
  expect(returnsSubtitle('NBFC')).toBe('Returns RBI lists for NBFCs, with the duties here that name each one.');
  expect(returnsSubtitle()).toBe('Returns RBI lists for every entity group, with the duties here that name each one.');
});

it('links a duty to its card on the document', () => {
  expect(dutyLink(duty('o 1'))).toBe('/documents/md%201?tab=obligations#ob-o%201');
});

it('shows two duties and counts the rest', () => {
  expect(dutiesShown([duty('a'), duty('b'), duty('c'), duty('d'), duty('e')])).toMatchObject({ more: 3 });
  expect(dutiesShown([duty('a')])).toMatchObject({ more: 0 });
});

it("explains RBI's footnote marks in RBI's words", () => {
  expect(footnoteText('@')).toBe('RBI: Master Directions will be issued soon.');
  expect(footnoteText(undefined)).toBeUndefined();
});

it('says what the returns calendar holds', () => {
  expect(calendarLine(6, 46)).toBe("Holds the 6 returns with an editor-checked due date on a set day. The other 40 aren't in it.");
  expect(calendarLine(2, 2)).toBe('Holds the 2 returns with an editor-checked due date on a set day.');
  expect(calendarLine(0, 46)).toBe('No return has a checked due date that fits a calendar yet.');
  expect(calendarCount([{ due: undefined }, { due: { inCalendar: true } as never }, { due: { inCalendar: false } as never }])).toBe(1);
  expect(returnsCalendarFilename(new Date(2026, 11, 26))).toBe('rbi-simplify-returns-2026-12-26.ics');
  expect(checkedLine({ para: '12' })).toBe('Checked by an editor, para 12');
});
