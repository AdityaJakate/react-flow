import type { DueFrequency, DueKind, DueRule, Obligation } from './types';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

export function fmtDate(iso?: string): string {
  if (!iso) return '';
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  return `${d} ${MONTHS[m - 1]} ${y}`;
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

export const PRIORITY_ORDER: Record<string, number> = { High: 0, Medium: 1, Low: 2 };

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
