import { isoDay } from '../../api/format';
import type { DueRule, RbiReturn, ReturnDue, ReturnDuty } from '../../api/types';

export const RETURNS_NOTE = "RBI's list gives no due dates. Where an editor has read one from RBI's text, it shows here; otherwise check the paragraph.";
export const UNCHECKED_DUE = 'Check the paragraph';
export const NO_CALENDAR = "No return has a checked due date that fits a calendar yet.";

/** A return's checked due rule in the shape the due label reads. */
export const returnDueRule = (d: ReturnDue): DueRule => ({
  kind: d.kind, frequency: d.frequency, withinDays: d.withinDays, event: d.event, dueOn: d.dueOn, referenceDate: d.referenceDate,
  text: d.text, para: d.para,
});

/** "Checked by an editor, para 12" */
export const checkedLine = (d: Pick<ReturnDue, 'para'>) => `Checked by an editor, para ${d.para}`;

/** How many of the rows go in the returns calendar. */
export const calendarCount = (rows: Pick<RbiReturn, 'due'>[]) => rows.filter((r) => r.due?.inCalendar).length;

/** What the calendar holds: "Holds the 6 returns with an editor-checked due date on a set day. The other 40 aren't in it." */
export function calendarLine(ready: number, total: number): string {
  if (ready === 0) return NO_CALENDAR;
  const holds = ready === 1 ? 'Holds the 1 return' : `Holds the ${ready} returns`;
  const rest = total - ready;
  const others = rest === 0 ? '' : rest === 1 ? " The other 1 isn't in it." : ` The other ${rest} aren't in it.`;
  return `${holds} with an editor-checked due date on a set day.${others}`;
}

/** "rbi-simplify-returns-2026-12-26.ics" */
export const returnsCalendarFilename = (today = new Date()) => `rbi-simplify-returns-${isoDay(today)}.ics`;

/** RBI's own footnote marks on its list, in RBI's words. */
export const FOOTNOTES: Record<string, string> = {
  '@': 'RBI: Master Directions will be issued soon.',
  '**': 'RBI: IFSC Banking Units (IBUs) report as per circular issued by IFSCA.',
};

export const footnoteText = (mark?: string) => (mark ? FOOTNOTES[mark] ?? `RBI's note: ${mark}` : undefined);

/** The page's subtitle: for the reader's entity type, or for every group. */
export function returnsSubtitle(entityType?: string): string {
  return entityType
    ? `Returns RBI lists for ${entityType}s, with the duties here that name each one.`
    : 'Returns RBI lists for every entity group, with the duties here that name each one.';
}

/** Link to a duty's card on its document's Obligations tab. */
export const dutyLink = (d: Pick<ReturnDuty, 'code' | 'documentCode'>) =>
  `/documents/${encodeURIComponent(d.documentCode)}?tab=obligations#ob-${encodeURIComponent(d.code)}`;

/** The first `first` duties and how many more there are. */
export function dutiesShown(duties: ReturnDuty[], first = 2) {
  return { shown: duties.slice(0, first), more: Math.max(0, duties.length - first) };
}

/** What the table's search box looks through. */
export const returnSearchText = (r: RbiReturn) =>
  [r.name, r.code, r.frequency, r.filer, r.mode, r.department, r.due?.words, ...r.duties.map((d) => d.title)].filter(Boolean).join(' ');
