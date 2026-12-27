import type { ReviewItem, ReviewState } from '../../api/admin';
import { countOf, fmtInstant } from '../../api/format';
import type { SourceTag } from '../../api/types';
import type { Tone } from '../../components/ui';

/** Where the duty's words came from, as the register tags them. */
export function reviewSourceTag(item: Pick<ReviewItem, 'reviewState' | 'reviewedBy' | 'reviewedAt' | 'source'>): SourceTag {
  if (item.reviewState === 'reviewed') return { kind: 'REVIEWED', reviewedBy: item.reviewedBy, reviewedAt: item.reviewedAt };
  if (item.source === 'editor') return { kind: 'REVIEWED' };
  return { kind: 'AI_UNCHECKED' };
}

/** A rule as editors type it: pretty JSON, or empty for everyone the document covers. */
export const ruleText = (rule: unknown) => (rule == null ? '' : JSON.stringify(rule, null, 2));

export type ParsedRule = { ok: true; rule: Record<string, unknown> | null } | { ok: false; error: string };

/** Reads the Rule box. Empty means everyone the document covers; the server checks what the rule says. */
export function parseRule(text: string): ParsedRule {
  if (!text.trim()) return { ok: true, rule: null };
  let value: unknown;
  try {
    value = JSON.parse(text);
  } catch (e) {
    return { ok: false, error: `This isn't valid JSON: ${(e as Error).message}` };
  }
  if (value === null || typeof value !== 'object' || Array.isArray(value)) {
    return { ok: false, error: 'A rule is a JSON object, such as {"attr": "entityType", "in": ["NBFC"]}.' };
  }
  return { ok: true, rule: value as Record<string, unknown> };
}

/** The row to open after `code` is marked reviewed: the one after it, else any other left, else none. */
export function nextAfter<T extends { code: string }>(items: T[], code: string): T | undefined {
  const i = items.findIndex((x) => x.code === code);
  // A duty opened by its code from elsewhere (Reports) isn't on this page: there is no next to go on to.
  if (i < 0) return undefined;
  return items[i + 1] ?? items.find((x) => x.code !== code);
}

/** "RBI's text, para 12", or without a paragraph when the duty names none. */
export const rbiTextHeading = (para?: string) => (para ? `RBI's text, para ${para}` : "RBI's text");

export const REVIEW_STATES: { value: ReviewState; label: string }[] = [{ value: 'unchecked', label: 'To check' }, { value: 'reviewed', label: 'Reviewed' }];

/** "214 to check", "1,032 reviewed", and "with reports" when only those are shown. The server counts them all. */
export function queueCountText(total: number, state: ReviewState, withReports = false): string {
  const base = `${total.toLocaleString('en-IN')} ${state === 'reviewed' ? 'reviewed' : 'to check'}`;
  return withReports ? `${base} with reports` : base;
}

type Reviewed = Pick<ReviewItem, 'reviewedBy' | 'reviewedAt' | 'source'>;

/** Who reviewed it and when, for a row: "Reviewed by asha, 12 Dec 2026". */
export function reviewedLine({ reviewedBy, reviewedAt, source }: Reviewed): string {
  if (!reviewedAt) return source === 'editor' ? 'Written by an editor' : 'Reviewed';
  return reviewedBy ? `Reviewed by ${reviewedBy}, ${fmtInstant(reviewedAt)}` : `Reviewed ${fmtInstant(reviewedAt)}`;
}

/** The same as a sentence, for the duty's own page: "Reviewed by asha on 12 Dec 2026." */
export function reviewedSentence({ reviewedBy, reviewedAt, source }: Reviewed): string {
  if (!reviewedAt) return source === 'editor' ? 'Written by an editor.' : 'Reviewed.';
  return `Reviewed${reviewedBy ? ` by ${reviewedBy}` : ''} on ${fmtInstant(reviewedAt)}.`;
}

/** "2 new reports" in amber, else "3 reports, all done", else nothing. */
export function reportBadge({ reportsNew, reportsTotal }: Pick<ReviewItem, 'reportsNew' | 'reportsTotal'>): { tone: Tone; text: string } | undefined {
  if (reportsNew > 0) return { tone: 'amber', text: countOf(reportsNew, 'new report', 'new reports') };
  if (reportsTotal > 0) return { tone: 'neutral', text: `${countOf(reportsTotal, 'report', 'reports')}, all done` };
  return undefined;
}

/** What an empty queue says, and how to see more. */
export function emptyQueueText(state: ReviewState, withReports: boolean): { title: string; body?: string } {
  if (withReports) return { title: 'No duties with reports with these filters.', body: 'Turn off Only duties with reports to see the rest.' };
  return { title: state === 'reviewed' ? 'No reviewed duties with these filters.' : 'Nothing left to check with these filters.' };
}
