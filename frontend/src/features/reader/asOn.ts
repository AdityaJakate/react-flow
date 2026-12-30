import { countOf, fmtDate, isoDay } from '../../api/format';
import type { AsOn, DocumentSummary, Link as DocLink, ParagraphChange, ParagraphNotice, ParagraphVersion } from '../../api/types';
import { linkGroupOf } from './reader';

/** The address key: `/documents/rbc?asOn=2026-03-31`. */
export const AS_ON_PARAM = 'asOn';
/** The days the server works a document out for. */
export const AS_ON_MIN = '1900-01-01';
export const AS_ON_MAX = '2100-12-31';

/** What the banner always says, in the server's words; used when an older server sends none. */
export const AS_ON_NOTE = 'Worked out from the dates we hold; it is not a record of what this site showed on that date.';
export const AS_ON_ERROR = 'Enter a full date, like 31/03/2026.';
export const FUTURE_LINE = "Changes RBI hasn't issued yet can't show here.";
export const TODAY_ONLY_LINE = "This tab shows today's position.";

/** A real day between 1900 and 2100 as YYYY-MM-DD, or undefined for anything else (a part-typed date, "0002-03-31"). */
export function parseAsOn(value?: string | null): string | undefined {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value < AS_ON_MIN || value > AS_ON_MAX) return undefined;
  const [y, m, d] = value.split('-').map(Number);
  const t = new Date(Date.UTC(y, m - 1, d));
  return t.getUTCMonth() === m - 1 && t.getUTCDate() === d ? value : undefined;
}

/** "Showing the position as on 31 Mar 2026" */
export const asOnTitle = (date: string) => `Showing the position as on ${fmtDate(date)}`;

/** "Working out the position as on 31 Mar 2026…" */
export const workingOutText = (date: string) => `Working out the position as on ${fmtDate(date)}…`;

/** "Not yet in force on 31 Mar 2026 (from 1 Apr 2027)", or without the start when it isn't known. */
export function notYetLine(date: string, inForceFrom?: string): string {
  return `Not yet in force on ${fmtDate(date)}${inForceFrom ? ` (from ${fmtDate(inForceFrom)})` : ''}`;
}

/** What a change notice adds in a dated view; nothing when the server didn't say. */
export function noticeOnDateText(n: Pick<ParagraphNotice, 'inForceOnDate'>): string {
  if (n.inForceOnDate === undefined) return '';
  return n.inForceOnDate ? ' · in force on that date' : ' · not yet in force on that date';
}

/** For a date before the document was issued: why every paragraph is dimmed. */
export function issuedAfterLine(doc: Pick<DocumentSummary, 'issuedOn'>, date: string): string | undefined {
  return doc.issuedOn > date
    ? `Issued on ${fmtDate(doc.issuedOn)}, after this date, so none of it was in force on ${fmtDate(date)}.`
    : undefined;
}

/** "In force from 1 Apr 2027", or that the date isn't given (a draft). */
export const amendmentFromText = (l: Pick<DocLink, 'effectiveOn'>) =>
  (l.effectiveOn ? `In force from ${fmtDate(l.effectiveOn)}` : 'Date not given');

/** The soonest date after today when a document that changes this one takes effect. */
export function nextChangeOn(links: DocLink[], today = new Date()): string | undefined {
  const day = isoDay(today);
  return links.filter((l) => linkGroupOf(l.relation) === 'changedBy' && !!l.effectiveOn && l.effectiveOn > day)
    .map((l) => l.effectiveOn!).sort()[0];
}

/** A quick pick: `value` undefined is today. */
export type QuickDate = { value?: string; label: string };

/**
 * The quick picks: today; 31 March last year; 31 March this year once it has passed; and the next change, when a
 * document that changes this one takes effect later.
 */
export function quickDates(today = new Date(), nextChange?: string): QuickDate[] {
  const y = today.getFullYear();
  const thisMarch = `${y}-03-31`;
  const picks: QuickDate[] = [{ label: 'Today' }, { value: `${y - 1}-03-31`, label: fmtDate(`${y - 1}-03-31`) }];
  if (isoDay(today) > thisMarch) picks.push({ value: thisMarch, label: fmtDate(thisMarch) });
  if (nextChange) picks.push({ value: nextChange, label: `${fmtDate(nextChange)} (next change)` });
  return picks;
}

/** A YYYY-MM-DD day as a local Date, for helpers that take "today". */
export function dayAsDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

// ---- Phase 3 (E3): RBI's text as it stood on the date ----

/** Who made a change: the amendment (by its title, else its code), or a later reading of RBI's page. */
export function changedByText(c: { by?: string; amendmentCode?: string; amendmentTitle?: string }): string {
  if (c.amendmentCode || c.by === 'amendment') return c.amendmentTitle ?? c.amendmentCode ?? 'an amendment';
  return "a later reading of RBI's page";
}

/** "Changed on 1 Jun 2026 by", for a paragraph whose text changed after the date shown; the amendment follows as a link. */
export function changedOnText(c: Pick<ParagraphChange, 'on'>): string {
  return c.on ? `Changed on ${fmtDate(c.on)} by` : 'Changed later by';
}

/** "Deleted on 1 Jun 2026", for a paragraph in force on the date and deleted later. */
export const deletedOnText = (on: string) => `Deleted on ${fmtDate(on)}`;

/** What the as-on view leaves out or marks, in one line: "Since then 4 paragraphs changed, 1 was deleted and 2 were added (not shown)." */
export function sinceLine(a: Pick<AsOn, 'changedSince' | 'deletedSince' | 'insertedSince'>): string | undefined {
  const parts: string[] = [];
  if (a.changedSince) parts.push(`${countOf(a.changedSince, 'paragraph', 'paragraphs')} changed`);
  if (a.deletedSince) parts.push(`${a.deletedSince.toLocaleString('en-IN')} ${a.deletedSince === 1 ? 'was' : 'were'} deleted`);
  if (a.insertedSince) parts.push(`${a.insertedSince.toLocaleString('en-IN')} ${a.insertedSince === 1 ? 'was' : 'were'} added (not shown, as they weren't there yet)`);
  if (!parts.length) return undefined;
  const list = parts.length === 1 ? parts[0] : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
  return `Since then ${list}.`;
}

/** "We hold RBI's text from 1 Jan 2023.", when the date shown is before the first text held. */
export function textFromLine(a: Pick<AsOn, 'date' | 'textFrom'>): string | undefined {
  return a.textFrom && a.date < a.textFrom ? `We hold RBI's text from ${fmtDate(a.textFrom)}.` : undefined;
}

/** "Text as amended by <amendment> from 1 Jun 2026", for the current view of a paragraph an amendment wrote. */
export function amendedFromText(v?: ParagraphVersion): string | undefined {
  if (!v || v.madeBy !== 'amendment') return undefined;
  return v.validFrom ? `from ${fmtDate(v.validFrom)}` : '';
}
