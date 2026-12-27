import { daysFromToday, fmtDate } from '../../api/format';
import type { Chapter, Link as DocLink, ParagraphNotice, ParagraphNoticeKind } from '../../api/types';

export const PARA_PREFIX = 'para-';
export const paraId = (no: string) => `${PARA_PREFIX}${no}`;
export const chapterHeadingId = (code: string) => `chapter-${code}`;

/** The paragraph number a hash such as "#para-11A" points at, or undefined. */
export function paraFromHash(hash: string): string | undefined {
  const id = decodeURIComponent(hash.replace(/^#/, ''));
  return id.startsWith(PARA_PREFIX) && id.length > PARA_PREFIX.length ? id.slice(PARA_PREFIX.length) : undefined;
}

/** The address of one paragraph, for copying: "{origin}/documents/{code}?tab=full#para-11A". */
export function paraUrl(origin: string, code: string, no: string): string {
  return `${origin}/documents/${encodeURIComponent(code)}?tab=full#${paraId(encodeURIComponent(no))}`;
}

/**
 * Where a paragraph is: the chapter holding it and its number as stored. A sub-paragraph such as "41(1)" that isn't
 * stored on its own lands on "41".
 */
export function findParagraph(chapters: Chapter[], no: string): { chapter: string; no: string } | undefined {
  const tries = [no, no.replace(/\s*\(.*$/, '')].filter((t, i, all) => t && all.indexOf(t) === i);
  for (const t of tries) {
    const c = chapters.find((ch) => ch.paragraphs.some((p) => p.no === t));
    if (c) return { chapter: c.code, no: t };
  }
  return undefined;
}

export const hasNotices = (c: Chapter) => c.paragraphs.some((p) => (p.notices?.length ?? 0) > 0);
const hasChange = (c: Chapter) => c.paragraphs.some((p) => (p.notices?.length ?? 0) > 0 || !!p.changeLabel);

/** The chapters open at first: the first one, every one with a changed paragraph, and the one a link points into. */
export function initialOpenChapters(chapters: Chapter[], target?: string): Set<string> {
  const open = new Set<string>();
  if (chapters[0]) open.add(chapters[0].code);
  for (const c of chapters) if (hasChange(c)) open.add(c.code);
  if (target) open.add(target);
  return open;
}

const NOTICE_WORDS: Record<ParagraphNoticeKind, { past: string; future: string; draft: string; from: 'in force from' | 'from' }> = {
  Changed: { past: 'Changed', future: 'change', draft: 'change', from: 'in force from' },
  Inserted: { past: 'Inserted', future: 'be inserted', draft: 'insert', from: 'in force from' },
  Deleted: { past: 'Deleted', future: 'be deleted', draft: 'delete', from: 'from' },
  Repealed: { past: 'Repealed', future: 'be repealed', draft: 'repeal', from: 'from' },
};

export type NoticeText = { before: string; after: string; when: 'future' | 'past' | 'draft' | 'undated' };

/**
 * A change notice as a sentence around the changing document's title:
 * "Changed by " X ", in force from 1 Apr 2026.", "Will change on 1 Apr 2027, by " X ".",
 * "Changed by " X ". Date not given here.", "A draft would change this: " X ".".
 */
export function noticeText(n: ParagraphNotice, today = new Date()): NoticeText {
  const w = NOTICE_WORDS[n.kind] ?? NOTICE_WORDS.Changed;
  if (n.statusKind === 'DRAFT') return { before: `A draft would ${w.draft} this: `, after: '.', when: 'draft' };
  if (!n.effectiveOn) return { before: `${w.past} by `, after: '. Date not given here.', when: 'undated' };
  const date = fmtDate(n.effectiveOn);
  if (daysFromToday(n.effectiveOn, today) > 0) return { before: `Will ${w.future} on ${date}, by `, after: '.', when: 'future' };
  return { before: `${w.past} by `, after: w.from === 'in force from' ? `, in force from ${date}.` : ` from ${date}.`, when: 'past' };
}

export type LinkGroupKind = 'changes' | 'changedBy' | 'other';
export type LinkGroup = { kind: LinkGroupKind; title: string; links: DocLink[] };

/**
 * The relation is worded from this document's side ("Changed by", "Repeals"), whichever document holds the link,
 * so the groups follow the words: `direction` only says which side the link is stored on.
 */
const CHANGES = new Set(['Changes', 'Repeals', 'Updates', 'Replaced', 'Withdrew', 'Moved rules into', 'Sanctions updates']);
const CHANGED_BY = new Set(['Changed by', 'Repealed by', 'Updated by', 'Replaced by', 'Withdrawn by']);

export function linkGroupOf(relation: string): LinkGroupKind {
  if (CHANGES.has(relation)) return 'changes';
  if (CHANGED_BY.has(relation)) return 'changedBy';
  return 'other';
}

const GROUP_TITLES: Record<LinkGroupKind, string> = {
  changes: 'What this document changes', changedBy: 'What changes this document', other: 'Other links',
};

/** Linked documents in groups, newest first: what this document changes, what changes it, and other links. Empty groups are left out. */
export function linkGroups(links: DocLink[]): LinkGroup[] {
  const groups = (['changes', 'changedBy', 'other'] as const).map((kind) => ({ kind, title: GROUP_TITLES[kind], links: [] as DocLink[] }));
  for (const l of links) groups.find((g) => g.kind === linkGroupOf(l.relation))!.links.push(l);
  for (const g of groups) g.links.sort((a, b) => b.issuedOn.localeCompare(a.issuedOn) || a.title.localeCompare(b.title));
  return groups.filter((g) => g.links.length > 0);
}
