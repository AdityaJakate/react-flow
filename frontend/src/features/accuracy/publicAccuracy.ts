import { countOf, fmtDate } from '../../api/format';
import type { GateCheck, PublicAccuracy, PublicScores, SourceKind } from '../../api/types';
import { reportTypeLabel } from '../reports/report';
import { gateChecks, percentText } from './accuracy';

/** Audit errors above this share send a duty type back to full second checks (the review rules' default). */
export const AUDIT_LIMIT_PERCENT = 2;

/**
 * The scores the public page leads with, in the design's words. `citationAccuracy` is scored at paragraph level, so it
 * says "paragraph"; the clause-level figure is its own card (CLAUSE_HEADLINE), shown once the server measures it.
 */
export const HEADLINES: { key: 'recall' | 'precision' | 'citationAccuracy'; label: string; target: number }[] = [
  { key: 'recall', label: 'Duties found (recall)', target: 90 },
  { key: 'precision', label: 'Duties that are right (precision)', target: 95 },
  { key: 'citationAccuracy', label: 'Citations to the right paragraph', target: 98 },
];

/** Clause-level citations: only pairs whose hand-checked duty names a clause; no target is set for it yet. */
export const CLAUSE_HEADLINE = {
  key: 'clauseAccuracy' as const,
  label: 'Citations to the right clause',
  hint: 'Where the hand-checked duty names a clause · no target yet',
};

export const AUDIT_LABEL = 'Audit errors in accepted lines';
export const auditHint = (limit = AUDIT_LIMIT_PERCENT) => `Over ${limit}% sends that duty type back to second checks`;

/** "Target 90% or more" */
export const targetHint = (target: number) => `Target ${target}% or more`;

/** "Complete documents only: 94%", or nothing when the server sent no such score. */
export function completeOnlyText(scores: PublicScores | undefined, key: keyof PublicScores): string | undefined {
  const v = scores?.[key];
  return v == null ? undefined : `Documents read in full: ${percentText(v)}`;
}

/** Each label in the order the page lists them, with where a line with it can go. */
export const LABEL_ROWS: { kind: SourceKind; where: string }[] = [
  { kind: 'REVIEWED', where: 'Everywhere, including calendar and eQomply' },
  { kind: 'AUTO_CHECKED', where: 'Register and exports, marked; calendar for low-risk types' },
  { kind: 'AI_UNCHECKED', where: 'Register only' },
  { kind: 'SECOND_CHECK_PENDING', where: 'Register only until signed' },
];

/** "1,204", or "Not counted" when the server left that label out. */
export const linesText = (n?: number) => (n == null ? 'Not counted' : n.toLocaleString('en-IN'));

const n = (v: GateCheck['value']) => (typeof v === 'number' ? v : Number.parseFloat(String(v)));

/** A gate check in a reader's words: "0 duties from documents that no longer apply". */
export function checkSentence(c: GateCheck): string {
  const count = n(c.value);
  const many = (one: string, more: string, rest: string) => (Number.isFinite(count) ? `${countOf(count, one, more)} ${rest}` : `${c.label}: ${c.value}`);
  switch (c.key) {
    case 'liveFromNotLiveDocuments': return many('duty', 'duties', 'from documents that no longer apply');
    case 'quotesShownNotVerified': return many('quote', 'quotes', "shown that aren't RBI's exact sentence");
    case 'quotesNotInText': return many('stored quote', 'stored quotes', "not found in RBI's text");
    case 'ambiguousCitations': return many('citation', 'citations', 'match more than one paragraph');
    case 'hiddenQuotesAwaitingReanchor': return many('quote', 'quotes', 'hidden until they are matched to RBI\'s text again');
    case 'documentsCapHit': return many('document', 'documents', 'whose AI reading hit the 25-duty limit');
    case 'documentsIncomplete': return many('document', 'documents', 'marked extraction incomplete');
    case 'undated': return `${c.value} of duties undated${c.target ? ` · target ${c.target}` : ''}`;
    default: return `${c.label}: ${c.value}${c.target ? ` · target ${c.target}` : ''}`;
  }
}

/** The weekly email's checks for the public page, worked out from `metrics` as the admin page does (no `gate.checks` is sent). */
export const publicChecks = (a?: PublicAccuracy) => gateChecks({ metrics: a?.metrics });

/** "Measured on 28 Dec 2026", from a day or an instant. */
export function measuredOnText(a?: PublicAccuracy): string | undefined {
  const on = a?.measuredOn ?? a?.latest?.ranAt;
  return on ? fmtDate(on.slice(0, 10)) : undefined;
}

/** "12 received · 3 being checked · 5 fixed · 2 no change, with the reason · most common: The date or deadline". */
export function reportsLine(r: PublicAccuracy['reportsThisMonth']): string | undefined {
  if (!r) return undefined;
  const parts = [`${(r.received ?? 0).toLocaleString('en-IN')} received`];
  if (r.beingChecked) parts.push(`${r.beingChecked.toLocaleString('en-IN')} being checked`);
  parts.push(`${(r.fixed ?? 0).toLocaleString('en-IN')} fixed`);
  parts.push(`${(r.noChange ?? 0).toLocaleString('en-IN')} no change, with the reason`);
  const top = r.topTypeLabel ?? (r.topType ? reportTypeLabel(r.topType) : undefined);
  if (top && (r.received ?? 0) > 0) parts.push(`most common: ${top}`);
  return parts.join(' · ');
}
