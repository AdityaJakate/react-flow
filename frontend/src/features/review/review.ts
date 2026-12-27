import type { ReviewItem } from '../../api/admin';
import type { SourceTag } from '../../api/types';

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
  return (i >= 0 ? items[i + 1] : undefined) ?? items.find((x) => x.code !== code);
}

/** "RBI's text, para 12", or without a paragraph when the duty names none. */
export const rbiTextHeading = (para?: string) => (para ? `RBI's text, para ${para}` : "RBI's text");

/** "214 unchecked", and how many on this page have reports when only those are shown. */
export function queueCountText(total: number, state: 'unchecked' | 'reviewed', withReports?: number): string {
  const base = `${total.toLocaleString('en-IN')} ${state}`;
  return withReports == null ? base : `${base} · ${withReports} on this page with reports`;
}
