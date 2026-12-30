import { fmtDate, isoDay } from '../../api/format';
import type { Bearer, Obligation, SourceTag } from '../../api/types';

const BEARER_TEXT: Record<Bearer, string> = {
  entity: 'The entity',
  rbi: 'RBI',
  customer: 'The customer',
  auditor: 'The auditor',
  other_body: 'Another body',
};

export const BEARERS = Object.keys(BEARER_TEXT) as Bearer[];

/** "The entity", "RBI"…; a missing bearer is the entity, as older servers mean it. An unknown one is named as sent. */
export const bearerText = (bearer?: Bearer | string): string => (bearer ? BEARER_TEXT[bearer as Bearer] ?? bearer : BEARER_TEXT.entity);

/** Not the entity's duty: RBI's, a customer's, an auditor's or another body's. A missing bearer is the entity's. */
export const isOthersDuty = (bearer?: Bearer | string) => !!bearer && bearer !== 'entity';

export const PENDING_BEARER = 'Still in the register: the change of who must do it waits for a second editor.';

/**
 * Not the entity's duty, but still in the register because an editor's change waits for a second check (the server
 * keeps it there until the check passes). Its bearer is shown, never hidden.
 */
export const othersDutyPending = (o: { bearer?: Bearer | string; sourceTag?: SourceTag | string }) =>
  isOthersDuty(o.bearer) && (typeof o.sourceTag === 'string' ? o.sourceTag : o.sourceTag?.kind) === 'SECOND_CHECK_PENDING';

// The words that open a condition in RBI's text. "provided further that" before "provided that", so the longer one wins.
const CONDITION = /\b(provided\s+(?:further\s+|also\s+)?that|unless|except\s+(?:where|when|that|in\s+cases?)|subject\s+to)\b/i;

/**
 * The part of RBI's sentence that starts with "provided that", "unless", "except where" or "subject to", up to the end
 * of that sentence: RBI's own words, never ours. Undefined when the quote has no such part.
 */
export function conditionOf(quote?: string): string | undefined {
  if (!quote) return undefined;
  const m = CONDITION.exec(quote);
  if (!m) return undefined;
  const rest = quote.slice(m.index);
  // To the end of the sentence: a full stop or semicolon followed by a space or the end, not "Rs. 5" or "5.2".
  const end = rest.search(/[.;](\s|$)/);
  const clause = (end >= 0 ? rest.slice(0, end) : rest).trim().replace(/[,:]+$/, '');
  return clause || undefined;
}

export type DateChip = { key: 'issued' | 'inForce' | 'firstDue'; text: string };

/**
 * The three dates of a duty, as far as they are known: "Issued 15 Jul 2024", "In force from 15 Jul 2024" (or "Starts
 * 1 Apr 2027" while that day is ahead), "First due 30 Jun 2027". `documentIssuedOn` stands in for an older server
 * that sends no issue date on the duty.
 */
export function dateChips(o: Pick<Obligation, 'issuedOn' | 'inForceFrom' | 'firstDueOn'>, documentIssuedOn?: string, today = new Date()): DateChip[] {
  const chips: DateChip[] = [];
  const issued = o.issuedOn ?? documentIssuedOn;
  if (issued) chips.push({ key: 'issued', text: `Issued ${fmtDate(issued)}` });
  if (o.inForceFrom) {
    chips.push({ key: 'inForce', text: isAhead(o.inForceFrom, today) ? `Starts ${fmtDate(o.inForceFrom)}` : `In force from ${fmtDate(o.inForceFrom)}` });
  }
  if (o.firstDueOn) chips.push({ key: 'firstDue', text: `First due ${fmtDate(o.firstDueOn)}` });
  return chips;
}

/** A YYYY-MM-DD day after today, in the reader's own calendar. */
export const isAhead = (iso: string, today = new Date()) => iso.slice(0, 10) > isoDay(today);
