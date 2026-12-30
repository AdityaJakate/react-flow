import type { ReviewItem, ReviewState } from '../../api/admin';
import { countOf, fmtInstant } from '../../api/format';
import type { SourceTag } from '../../api/types';
import type { Tone } from '../../components/ui';

type Tagged = Pick<ReviewItem, 'reviewState' | 'reviewedBy' | 'reviewedAt' | 'source'> & Partial<Pick<ReviewItem, 'sourceTag' | 'address' | 'secondCheck'>>;

/**
 * Where the duty's words came from, as the register tags them. An unchecked AI duty is "Passed automatic checks" only
 * when the server says so; it is never worked out here from the checks, because the server's rule has more to it.
 */
export function reviewSourceTag(item: Tagged): SourceTag {
  // The server sends the kind alone ("AUTO_CHECKED"); an object is read the same way.
  const sent = typeof item.sourceTag === 'string' ? { kind: item.sourceTag } : item.sourceTag;
  // An editor's change or a high-risk accept that waits for a second editor: the server says so, whatever the state.
  if (sent?.kind === 'SECOND_CHECK_PENDING' || item.secondCheck?.state === 'pending') {
    const reason = item.secondCheck?.reason ?? (typeof item.sourceTag === 'object' ? item.sourceTag.secondCheckReason : undefined);
    return { kind: 'SECOND_CHECK_PENDING', ...(reason ? { secondCheckReason: reason } : {}) };
  }
  if (item.reviewState === 'reviewed') {
    const address = sent?.kind === 'REVIEWED' && sent.address ? sent.address : item.address;
    return { kind: 'REVIEWED', reviewedBy: item.reviewedBy, reviewedAt: item.reviewedAt, ...(address ? { address } : {}) };
  }
  if (item.source === 'editor') return { kind: 'REVIEWED' };
  if (sent?.kind === 'AUTO_CHECKED') return { kind: 'AUTO_CHECKED' };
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

/** Still to check: not checked by an editor, and not waiting for a second check. */
export const toCheck = (x: Pick<ReviewItem, 'reviewState' | 'secondCheck'>) => x.reviewState !== 'reviewed' && x.secondCheck?.state !== 'pending';

/**
 * In a document's list, which holds checked lines too: the next line still to check after `code`, wrapping round to
 * the top, else none.
 */
export function nextToCheck<T extends { code: string } & Pick<ReviewItem, 'reviewState' | 'secondCheck'>>(items: T[], code: string): T | undefined {
  const i = items.findIndex((x) => x.code === code);
  if (i < 0) return undefined;
  return [...items.slice(i + 1), ...items.slice(0, i)].find(toCheck);
}

/** Says what the marks in RBI's text mean; the quoted sentence only when one is marked. */
export const markLegend = (quoteMarked: boolean) =>
  (quoteMarked ? 'Highlighted: the exact sentence quoted. Underlined: meaning words such as shall, may and provided that.'
    : 'Underlined: meaning words such as shall, may and provided that.');

/** "RBI's text, para 12", or without a paragraph when the duty names none. */
export const rbiTextHeading = (para?: string) => (para ? `RBI's text, para ${para}` : "RBI's text");

export const REVIEW_STATES: { value: ReviewState; label: string }[] = [{ value: 'unchecked', label: 'To check' }, { value: 'reviewed', label: 'Reviewed' }];

/** "214 to check", "1,032 reviewed", and "with reports" when only those are shown. The server counts them all. */
export function queueCountText(total: number, state: ReviewState, withReports = false): string {
  const base = `${total.toLocaleString('en-IN')} ${state === 'reviewed' ? 'reviewed' : 'to check'}`;
  return withReports ? `${base} with reports` : base;
}

/** "31 duties in this document", and "with reports" when only those are shown. */
export function documentCountText(total: number, withReports = false): string {
  const base = `${total.toLocaleString('en-IN')} ${total === 1 ? 'duty' : 'duties'} in this document`;
  return withReports ? `${base} with reports` : base;
}

type Reviewed = Pick<ReviewItem, 'reviewedBy' | 'reviewedAt' | 'source'>;

/** Who checked it and when, for a row in the editors' queue: "Checked by asha · 12 Dec 2026". */
export function reviewedLine({ reviewedBy, reviewedAt, source }: Reviewed): string {
  if (!reviewedAt) return source === 'editor' ? 'Written by an editor' : 'Checked by an editor';
  return `Checked by ${reviewedBy ?? 'an editor'} · ${fmtInstant(reviewedAt)}`;
}

/** The same as a sentence, for the duty's own page: "Checked by asha on 12 Dec 2026." */
export function reviewedSentence({ reviewedBy, reviewedAt, source }: Reviewed): string {
  if (!reviewedAt) return source === 'editor' ? 'Written by an editor.' : 'Checked by an editor.';
  return `Checked by ${reviewedBy ?? 'an editor'} on ${fmtInstant(reviewedAt)}.`;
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

/**
 * The line as the audit shows it: without who accepted it or when, and without who made a change, so the audit stays
 * blind even if a server sends them.
 */
export function blindItem(d: ReviewItem): ReviewItem {
  const tag = typeof d.sourceTag === 'object' && d.sourceTag ? { ...d.sourceTag, reviewedBy: undefined, reviewedAt: undefined } : d.sourceTag;
  return { ...d, reviewedBy: undefined, reviewedAt: undefined, sourceTag: tag,
    ...(d.secondCheck ? { secondCheck: { ...d.secondCheck, by: undefined } } : {}) };
}
