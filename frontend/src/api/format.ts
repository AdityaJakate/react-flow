import type { DueFrequency, DueKind, DueRule, Obligation } from './types';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

export function fmtDate(iso?: string): string {
  if (!iso) return '';
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  return `${d} ${MONTHS[m - 1]} ${y}`;
}

const pad2 = (n: number) => String(n).padStart(2, '0');

/** "07:30", in the reader's local time. */
export function fmtTime(iso?: string): string {
  if (!iso) return '';
  const d = new Date(iso);
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
}

/** "26 Dec 2026, 07:30", or "26 Dec, 07:30" without the year, in the reader's local time. */
export function fmtDateTime(iso?: string, { year = true }: { year?: boolean } = {}): string {
  if (!iso) return '';
  const d = new Date(iso);
  return `${d.getDate()} ${MONTHS[d.getMonth()]}${year ? ` ${d.getFullYear()}` : ''}, ${fmtTime(iso)}`;
}

const plural = (n: number, unit: string) => `${n} ${unit}${n === 1 ? '' : 's'}`;

/** "1 report", "1,032 reports": the number with the word that fits it. */
export const countOf = (n: number, one: string, many: string) => `${n.toLocaleString('en-IN')} ${n === 1 ? one : many}`;

/** "in 4 hours", "5 minutes ago", "in under a minute". Rounds to the nearest whole unit. */
export function fmtFromNow(iso: string, now = new Date()): string {
  const ms = new Date(iso).getTime() - now.getTime();
  const minutes = Math.round(Math.abs(ms) / 60_000);
  if (minutes < 1) return ms >= 0 ? 'in under a minute' : 'just now';
  const hours = Math.round(minutes / 60);
  const days = Math.round(minutes / 1440);
  const span = minutes < 60 ? plural(minutes, 'minute') : hours < 24 ? plural(hours, 'hour') : plural(days, 'day');
  return ms >= 0 ? `in ${span}` : `${span} ago`;
}

/** "12 sec", "3 min 5 sec", "1 hr 4 min". */
export function fmtDuration(ms: number): string {
  const sec = Math.round(Math.max(ms, 0) / 1000);
  if (sec < 1) return 'under 1 sec';
  if (sec < 60) return `${sec} sec`;
  const min = Math.floor(sec / 60);
  if (min < 60) return sec % 60 ? `${min} min ${sec % 60} sec` : `${min} min`;
  return min % 60 ? `${Math.floor(min / 60)} hr ${min % 60} min` : `${Math.floor(min / 60)} hr`;
}

export function daysFromToday(iso: string, today = new Date()): number {
  const t = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  return Math.round((Date.UTC(y, m - 1, d) - t) / 86400000);
}

export function inLastDays(iso: string, days: number, today = new Date()): boolean {
  const n = daysFromToday(iso, today);
  return n <= 0 && n >= -days;
}

export function lakh(n?: number): string {
  return n == null ? '' : `₹${n.toLocaleString('en-IN', { maximumFractionDigits: 2 })} lakh`;
}

/** A server instant (ISO, UTC) as a date in the reader's own time zone, e.g. "20 Dec 2026". */
export function fmtInstant(iso?: string): string {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : `${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()}`;
}

const capitalise = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

/** The first paragraph of a citation such as "12, 14". */
export function firstPara(para?: string): string | undefined {
  const first = para?.split(',')[0].trim();
  return first || undefined;
}

/** The obligation's due rule, or one made from the older fields when the server sent none. */
export function dueRuleOf(o: Pick<Obligation, 'due' | 'dueOn' | 'para'>): DueRule {
  if (o.due) return o.due;
  return o.dueOn ? { kind: 'fixed', dueOn: o.dueOn, para: firstPara(o.para) } : { kind: 'undated', para: firstPara(o.para) };
}

const FREQUENCY_WORD: Record<DueFrequency, string> = {
  daily: 'day', weekly: 'week', fortnightly: 'fortnight', monthly: 'month', quarterly: 'quarter', half_yearly: 'six months', annual: 'year',
};
const FREQUENCY_ORDER: DueFrequency[] = ['daily', 'weekly', 'fortnightly', 'monthly', 'quarterly', 'half_yearly', 'annual'];

const isFuture = (iso: string, today: Date) => daysFromToday(iso, today) > 0;

function undatedText(para?: string): string {
  return para ? `Undated: check para ${para}` : 'Undated: check the text';
}

function recurringText(r: DueRule, today: Date): string {
  // When the event is the whole wording ("Every Friday", "Every 3 years"), the wording says it best.
  if (!r.frequency || (r.event && r.event === r.text)) return capitalise(r.event ?? r.text ?? 'Repeats');
  const parts = [`Every ${FREQUENCY_WORD[r.frequency]}`];
  if (r.event) parts.push(r.event);
  if (r.effectiveFrom && isFuture(r.effectiveFrom, today)) parts.push(`from ${fmtDate(r.effectiveFrom)}`);
  return parts.join(', ');
}

function eventText(r: DueRule): string {
  if (r.withinDays != null) {
    const span = `Within ${r.withinDays} ${r.withinDays === 1 ? 'day' : 'days'}`;
    return r.event ? `${span} of ${r.event}` : span;
  }
  return capitalise(r.event ?? r.text ?? 'When it happens');
}

/** When a duty is due, in plain words: "Due 31 Mar 2027", "Every quarter", "Within 14 days of classification". */
export function dueText(r: DueRule, today = new Date()): string {
  switch (r.kind) {
    case 'fixed':
      if (!r.dueOn) return undatedText(r.para);
      return daysFromToday(r.dueOn, today) < 0 ? `Date passed: ${fmtDate(r.dueOn)}` : `Due ${fmtDate(r.dueOn)}`;
    case 'recurring': return recurringText(r, today);
    case 'event': return eventText(r);
    case 'ongoing': return r.effectiveFrom ? `Ongoing from ${fmtDate(r.effectiveFrom)}` : 'Ongoing';
    case 'takes_effect':
      if (!r.effectiveFrom) return 'Takes effect';
      return isFuture(r.effectiveFrom, today) ? `Takes effect ${fmtDate(r.effectiveFrom)}` : `In effect from ${fmtDate(r.effectiveFrom)}`;
    default: return undatedText(r.para);
  }
}

/** The "as on" date that figures are measured at, kept apart from the deadline. */
export function referenceText(r: DueRule): string | undefined {
  return r.referenceDate ? `Figures as on ${r.referenceDate}` : undefined;
}

/** A fixed date in the next 30 days. */
export function isDueSoon(r: DueRule, today = new Date()): boolean {
  if (r.kind !== 'fixed' || !r.dueOn) return false;
  const n = daysFromToday(r.dueOn, today);
  return n >= 0 && n <= 30;
}

const DUE_GROUP: Record<DueKind, number> = { fixed: 0, recurring: 1, event: 2, ongoing: 3, takes_effect: 4, undated: 5 };

/** Sorts fixed dates first (earliest first), then repeating duties (daily first), events, ongoing duties, and undated last. */
export function dueSortKey(r: DueRule): string {
  const group = r.kind === 'fixed' && !r.dueOn ? DUE_GROUP.undated : DUE_GROUP[r.kind] ?? DUE_GROUP.undated;
  let within = '';
  if (r.kind === 'fixed') within = r.dueOn ?? '';
  else if (r.kind === 'recurring') within = String(r.frequency ? FREQUENCY_ORDER.indexOf(r.frequency) : FREQUENCY_ORDER.length);
  else if (r.kind === 'event') within = String(r.withinDays ?? 99999).padStart(5, '0');
  else if (r.kind === 'ongoing' || r.kind === 'takes_effect') within = r.effectiveFrom ?? '';
  return `${group}|${within}`;
}

/** An undated duty: no rule, or a fixed rule without its date. */
export const isUndated = (r: DueRule) => r.kind === 'undated' || (r.kind === 'fixed' && !r.dueOn);

const pad = (n: number) => String(n).padStart(2, '0');

/** A date as YYYY-MM-DD; today by default, in the reader's own time zone. */
export function isoDay(d = new Date()): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** The date n days after (or, for a negative n, before) a YYYY-MM-DD date. */
export function addDays(iso: string, n: number): string {
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  const t = new Date(Date.UTC(y, m - 1, d + n));
  return `${t.getUTCFullYear()}-${pad(t.getUTCMonth() + 1)}-${pad(t.getUTCDate())}`;
}

/** Day d of month m (0-based) of year y, moved back to the month's last day when the month is shorter. */
function dateIn(y: number, m: number, d: number): string {
  const last = new Date(Date.UTC(y, m + 1, 0)).getUTCDate();
  const t = new Date(Date.UTC(y, m, Math.min(d, last)));
  return `${t.getUTCFullYear()}-${pad(t.getUTCMonth() + 1)}-${pad(t.getUTCDate())}`;
}

/** "today", "tomorrow" or "in 12 days". */
export function inDaysText(days: number): string {
  if (days === 0) return 'today';
  if (days === 1) return 'tomorrow';
  return `in ${days} days`;
}

const MONTH_NAMES = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august', 'september', 'october', 'november', 'december'];
const MONTH = `(${MONTH_NAMES.join('|')})`;
const ORDINALS = /\b\d{1,2}(?:st|nd|rd|th)\b/gi;
/** Words that make a wording too loose to date exactly: a span of days, a figure date, a condition, several kinds of day. */
const LOOSE = /\b(within|working|as on|as at|first|last|until|unless|or|others?|after (?:january|february|march|april|may|june|july|august|september|october|november|december))\b/i;
const AFTER_QUARTER = /\bafter (?:the end of )?(?:each|every|the) quarter\b|\bof the (?:following|next|succeeding) month\b/i;
const AFTER_HALF = /\bafter (?:the end of )?(?:each|every|the) (?:half|half-year|half year|six months)\b|\bof the (?:following|next|succeeding) month\b/i;
/** The months a "by the Nth" day falls in, 0-based: every month, or the month after each quarter or half-year ends (Mar, Jun, Sep, Dec). */
const MONTHS_AFTER: Partial<Record<DueFrequency, number[]>> = {
  monthly: [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11], quarterly: [0, 3, 6, 9], half_yearly: [3, 9],
};
/** How many calendar dates a year a wording such as "June 15 and December 15" must name. */
const DATES_A_YEAR: Partial<Record<DueFrequency, number>> = { annual: 1, half_yearly: 2, quarterly: 4 };

type Day = { month: number; day: number };
/** The days of the year a duty falls on, and whether it is due the day before each ("Before July 31"). */
type DatePattern = { days: Day[]; before: boolean };

/** Every calendar date a wording names: "September 30", "15 July", "the 30th of June". */
function calendarDates(text: string): Day[] {
  const found = [
    ...[...text.matchAll(new RegExp(`\\b${MONTH}\\s+(\\d{1,2})\\b`, 'gi'))].map((m) => ({ month: m[1], day: m[2] })),
    ...[...text.matchAll(new RegExp(`\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?${MONTH}\\b`, 'gi'))].map((m) => ({ month: m[2], day: m[1] })),
  ];
  return found.map((f) => ({ month: MONTH_NAMES.indexOf(f.month.toLowerCase()), day: parseInt(f.day, 10) }))
    .filter((d) => d.day >= 1 && d.day <= 31);
}

/** The one day of the month a wording names ("by the 7th", "15th of the month after each quarter"), or undefined. */
function dayOfMonth(text: string): number | undefined {
  const all = text.match(ORDINALS) ?? [];
  if (all.length !== 1) return undefined;
  const day = parseInt(all[0], 10);
  return day >= 1 && day <= 31 ? day : undefined;
}

/** For one wording: the days a year it falls on, or undefined when it can't be dated exactly. */
function datePattern(text: string, frequency: DueFrequency): DatePattern | undefined {
  if (LOOSE.test(text)) return undefined;
  const before = /\bbefore\b/i.test(text) && !/\bon or before\b/i.test(text);
  // Named dates: "By September 30 each year", "June 15 and December 15", "15 July, 15 October, 15 January, 15 April".
  const dates = calendarDates(text);
  if (dates.length > 0) return dates.length === DATES_A_YEAR[frequency] ? { days: dates, before } : undefined;
  // "and" joins several days or duties ("9th, 16th, 23rd and"), which only named dates may do.
  if (/\band\b/i.test(text)) return undefined;
  if (frequency === 'quarterly' && !AFTER_QUARTER.test(text)) return undefined;
  if (frequency === 'half_yearly' && !AFTER_HALF.test(text)) return undefined;
  if (frequency === 'monthly' && /\b(quarter|half|year)/i.test(text)) return undefined;
  const months = MONTHS_AFTER[frequency];
  const day = dayOfMonth(text);
  return months && day ? { days: months.map((month) => ({ month, day })), before } : undefined;
}

/**
 * The next date a repeating duty falls due, on or after today, when its wording dates it exactly:
 * monthly, quarterly, half-yearly or annual with one named day ("by the 7th", "By the 15th of the month after
 * each quarter") or with its calendar dates ("By September 30 each year", "June 15 and December 15").
 * Quarters and half-years end in March, June, September and December.
 * Undefined for anything looser ("within 7 working days", "as on March 31"), so it is never a guess.
 */
export function nextDueOn(r: DueRule, today = new Date()): string | undefined {
  if (r.kind !== 'recurring' || !r.frequency) return undefined;
  const pattern = [r.event, r.text].filter((t): t is string => !!t).map((t) => datePattern(t, r.frequency!)).find(Boolean);
  if (!pattern) return undefined;
  let start = isoDay(today);
  if (r.effectiveFrom && r.effectiveFrom.slice(0, 10) > start) start = r.effectiveFrom.slice(0, 10);
  const year = Number(start.slice(0, 4));
  const dates = [year, year + 1, year + 2].flatMap((y) => pattern.days.map((d) => {
    const on = dateIn(y, d.month, d.day);
    return pattern.before ? addDays(on, -1) : on;
  }));
  return dates.filter((on) => on >= start).sort()[0];
}

/** The date a duty is next due, when we know it exactly: a fixed date, or the next date of a repeating duty. */
export function dueDateOf(r: DueRule, today = new Date()): string | undefined {
  if (r.kind === 'fixed') return r.dueOn;
  return nextDueOn(r, today);
}

export type DueWindow = '30' | '31-90';
/** Which window a date falls in: the next 30 days (today included), 31 to 90 days, or neither. */
export function dueWindowOf(iso: string | undefined, today = new Date()): DueWindow | undefined {
  if (!iso) return undefined;
  const n = daysFromToday(iso, today);
  if (n >= 0 && n <= 30) return '30';
  if (n >= 31 && n <= 90) return '31-90';
  return undefined;
}

const CHAPTER_SLASH = /^([IVXLCDM]+)\s*\/\s*(.+)$/;
const ANNEX_SLASH = /^(Annex(?:ure)?\s+[^/]+?)\s*\/\s*(.+)$/i;

/**
 * A cited address as readers see it (phase 3 clause addresses): "IV/2(1)(b)" → "Ch IV, 2(1)(b)", "Annex II/3" →
 * "Annex II, 3". Other forms ("Ch IV, 2(1)(b)", "Para 5.1", "5.1 proviso", "7 Explanation 1") stay as they are.
 */
export function readableAddress(address?: string | null): string | undefined {
  const a = address?.trim();
  if (!a) return undefined;
  const ch = a.match(CHAPTER_SLASH);
  if (ch) return `Ch ${ch[1]}, ${ch[2]}`;
  const annex = a.match(ANNEX_SLASH);
  if (annex) return `${annex[1]}, ${annex[2]}`;
  return a;
}

/**
 * Where a duty is cited, in the middle of a sentence. The server sends addresses in reader form ("Para 5(2)(b)",
 * "Ch IV, 2(1)(b)", "Para 5.1 proviso", "Annex I, 3", "Appendix A"): "Para" becomes "para" and the rest stay as
 * they are, as the server's own lines word them. A bare number ("5.1 proviso", from an older server) gets "para";
 * with no address, "para 5" from the paragraph.
 */
export function whereCited(address?: string | null, para?: string | null): string | undefined {
  const a = readableAddress(address);
  if (a) {
    if (/^para(graph)?\s/i.test(a)) return `para ${a.replace(/^para(graph)?\s+/i, '')}`;
    return /^[\d(]/.test(a) ? `para ${a}` : a;
  }
  return para ? `para ${para}` : undefined;
}

/** The same at the start of a line: "Ch IV, 2(1)(b)" or "Para 5.1 proviso". */
export function whereCitedTitle(address?: string | null, para?: string | null): string | undefined {
  const w = whereCited(address, para);
  return w && w.charAt(0).toUpperCase() + w.slice(1);
}
