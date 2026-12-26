import { addDays, daysFromToday, dueDateOf, dueRuleOf, dueText, dueWindowOf, fmtDate, fmtInstant, isoDay, type DueWindow } from '../../api/format';
import type { Change, DocumentSummary, Obligation, Profile, SiteChange, TakesEffectEvent } from '../../api/types';

/** With no stored last visit, "new" means issued in this many days. */
export const FIRST_VISIT_DAYS = 30;
/** Rows shown before "Show all". */
export const LIST_CAP = 20;
/** A document added more than this many days after it was issued says when it was added. */
export const LATE_ADD_DAYS = 7;

/**
 * Where "since your last visit" starts. On a first visit it is 30 days ago by issue date, because every document
 * here was loaded on the same day and the day it was added says nothing about when RBI issued it.
 */
export type Since = { firstVisit: true; day: string } | { firstVisit: false; at: string };

export function sinceOf(lastVisit: string | undefined, today = new Date()): Since {
  return lastVisit ? { firstVisit: false, at: lastVisit } : { firstVisit: true, day: addDays(isoDay(today), -FIRST_VISIT_DAYS) };
}

/** "15 Dec 2026": the day the period starts, in the reader's time zone. */
export const sinceDate = (s: Since) => (s.firstVisit ? fmtDate(s.day) : fmtInstant(s.at));

/** The instant the period starts, for comparing with server instants. */
const sinceMs = (s: Since) => (s.firstVisit ? new Date(`${s.day}T00:00:00`).getTime() : Date.parse(s.at));

/** The instant the period starts as ISO-8601 UTC, for asking the server. */
export const sinceInstant = (s: Since) => new Date(sinceMs(s)).toISOString();

const byNewest = (a: DocumentSummary, b: DocumentSummary) =>
  (b.addedAt ?? '').localeCompare(a.addedAt ?? '') || b.issuedOn.localeCompare(a.issuedOn) || a.code.localeCompare(b.code);

/** Documents new since the period started: issued in it on a first visit, added here after it on later visits. Newest first. */
export function newDocuments(docs: DocumentSummary[], since: Since, today = new Date()): DocumentSummary[] {
  if (since.firstVisit) {
    const end = isoDay(today);
    return docs.filter((d) => d.issuedOn >= since.day && d.issuedOn <= end)
      .sort((a, b) => b.issuedOn.localeCompare(a.issuedOn) || a.code.localeCompare(b.code));
  }
  const from = sinceMs(since);
  return docs.filter((d) => !!d.addedAt && Date.parse(d.addedAt) > from).sort(byNewest);
}

/** True when the document reached this site more than a week after RBI issued it. */
export function addedLate(d: Pick<DocumentSummary, 'addedAt' | 'issuedOn'>): boolean {
  if (!d.addedAt) return false;
  const added = new Date(d.addedAt);
  return daysFromToday(d.issuedOn, added) < -LATE_ADD_DAYS;
}

/** For drafts: "Comments by 15 Jan 2027", "Comments closed 15 Jan 2027", or that the date isn't given. Nothing for other documents. */
export function commentLine(d: Pick<DocumentSummary, 'statusKind' | 'commentBy'>, today = new Date()): string | undefined {
  if (d.statusKind !== 'DRAFT') return undefined;
  if (!d.commentBy) return "Comment date not given here. Check RBI's page.";
  return daysFromToday(d.commentBy, today) >= 0 ? `Comments by ${fmtDate(d.commentBy)}` : `Comments closed ${fmtDate(d.commentBy)}`;
}

export type DueItem = {
  key: string; on: string;
  /** A duty from the register, or a document's own deadline. */
  obligation?: Obligation; document?: DocumentSummary;
  /** "Every quarter" for a repeating duty. */
  repeats?: string;
};

/**
 * What falls due in the next 30 days and in 31 to 90 days: fixed dates and the exact next date of repeating duties,
 * plus documents' own deadlines. A draft's comment date is not a duty, so drafts are left out. Soonest first.
 */
export function dueItems(obligations: Obligation[], docs: DocumentSummary[], today = new Date()): Record<DueWindow, DueItem[]> {
  const out: Record<DueWindow, DueItem[]> = { '30': [], '31-90': [] };
  for (const o of obligations) {
    const rule = dueRuleOf(o);
    const on = dueDateOf(rule, today);
    const window = dueWindowOf(on, today);
    if (window) out[window].push({ key: `o-${o.code}`, on: on!, obligation: o, repeats: rule.kind === 'recurring' ? dueText(rule, today) : undefined });
  }
  for (const d of docs) {
    if (!d.deadline || d.statusKind === 'DRAFT') continue;
    const window = dueWindowOf(d.deadline.on, today);
    if (window) out[window].push({ key: `d-${d.code}`, on: d.deadline.on, document: d });
  }
  const order = (a: DueItem, b: DueItem) => a.on.localeCompare(b.on) || a.key.localeCompare(b.key);
  out['30'].sort(order); out['31-90'].sort(order);
  return out;
}

/** Takes-effect dates in the next 12 months, today included, soonest first. */
export function upcomingEvents(events: TakesEffectEvent[], today = new Date()): TakesEffectEvent[] {
  return events.filter((e) => e.on && daysFromToday(e.on, today) >= 0 && daysFromToday(e.on, today) <= 365)
    .sort((a, b) => a.on!.localeCompare(b.on!));
}

export type ChangeCounts = { added: number; changed: number; retired: number };

/** How many duties a document added, changed and retired after the period started. Reviews are not changes. */
export function changeCounts(changes: Change[], since: Since): ChangeCounts {
  const from = sinceMs(since);
  const counts: ChangeCounts = { added: 0, changed: 0, retired: 0 };
  for (const c of changes) if (c.kind !== 'reviewed' && Date.parse(c.changedAt) > from) counts[c.kind] += 1;
  return counts;
}

export type DocumentChanges = { code: string; title: string; text: string };

/**
 * The site-wide change feed as one row per document, in the feed's order (newest change first), with what it did to
 * the register after the period started: "34 added · 3 changed". Documents with only reviews are left out.
 * `titleOf` gives a document's short title where the page has it; otherwise the feed's title is used.
 */
export function changesByDocument(changes: SiteChange[], since: Since, titleOf: (code: string) => string | undefined = () => undefined): DocumentChanges[] {
  const byDoc = new Map<string, { title: string; changes: SiteChange[] }>();
  for (const c of changes) {
    const entry = byDoc.get(c.documentCode) ?? { title: titleOf(c.documentCode) ?? c.documentTitle, changes: [] };
    entry.changes.push(c);
    byDoc.set(c.documentCode, entry);
  }
  return [...byDoc].map(([code, e]) => ({ code, title: e.title, text: countsText(changeCounts(e.changes, since)) }))
    .filter((r) => r.text);
}

/** "34 added · 3 changed · 7 retired", leaving out the parts that are zero. */
export function countsText(c: ChangeCounts): string {
  return (['added', 'changed', 'retired'] as const).filter((k) => c[k] > 0).map((k) => `${c[k]} ${k}`).join(' · ');
}

/** "an NBFC", "a PB": the article for a type's short code, read letter by letter. */
export function withArticle(code: string): string {
  return /^[AEFHILMNORSX]/i.test(code) ? `an ${code}` : `a ${code}`;
}

/** "What's new and what falls due for an NBFC in the Middle Layer." */
export function overviewSubtitle(profile: Profile, mine: boolean): string {
  if (!mine) return 'Everything RBI has issued that is loaded here, for every entity type.';
  const layer = typeof profile.layer === 'string' && profile.layer ? ` in the ${profile.layer}` : '';
  return `What's new and what falls due for ${withArticle(profile.entityType ?? '')}${layer}.`;
}
