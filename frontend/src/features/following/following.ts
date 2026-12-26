import { fmtInstant } from '../../api/format';
import type { ChangeKind, DocumentSummary, DutyFunction, Obligation, SiteChange } from '../../api/types';
import { FUNCTION_LABEL, dutyTypeLabel } from '../../components/DutyBadges';

/** What can be followed: a document, or a theme (a duty type, a Who, or a search term). */
export type FollowKind = 'doc' | 'dutyType' | 'who' | 'term';
export type FollowItem = {
  kind: FollowKind;
  /** The document code, duty type, function code or the words searched for. */
  value: string;
  label: string;
  /** When it was followed (an instant). */
  since: string;
};
export type FollowTarget = Pick<FollowItem, 'kind' | 'value'>;

/** The list lives in this browser only, under this key. */
export const FOLLOWING_KEY = 'rbi.following';
export const FOLLOW_LIMIT = 50;
export const LIMIT_TEXT = 'You can follow up to 50 things. Stop following one to add another.';
export const BLOCKED_TEXT = "Your browser isn't letting this site keep a list, so following doesn't work here.";
export const PRIVACY_TEXT = "Kept in this browser only. Nothing is sent to us, and it won't carry to another browser or device.";

export const KIND_LABELS: Record<FollowKind, string> = { doc: 'Document', dutyType: 'Duty type', who: 'Who', term: 'Search term' };
const KINDS = Object.keys(KIND_LABELS) as FollowKind[];

const isItem = (x: unknown): x is FollowItem => {
  const i = x as FollowItem;
  return !!i && KINDS.includes(i.kind) && typeof i.value === 'string' && !!i.value && typeof i.label === 'string'
    && typeof i.since === 'string' && !Number.isNaN(Date.parse(i.since));
};

/** The stored list, leaving out anything that isn't a well-formed item, and repeats. A broken value is an empty list. */
export function parseFollowing(raw: string | null | undefined): FollowItem[] {
  if (!raw) return [];
  try {
    const list = JSON.parse(raw);
    if (!Array.isArray(list)) return [];
    const items = list.filter(isItem);
    return items.filter((item, i) => items.findIndex((x) => sameTarget(x, item)) === i).slice(0, FOLLOW_LIMIT);
  } catch {
    return [];
  }
}

export const sameTarget = (a: FollowTarget, b: FollowTarget) => a.kind === b.kind && a.value === b.value;

export type AddResult = { list: FollowItem[]; outcome: 'added' | 'already' | 'full' };

/** The list with the item added at the top, unless it is there already or the list is full. */
export function addFollow(list: FollowItem[], item: FollowItem): AddResult {
  if (list.some((i) => sameTarget(i, item))) return { list, outcome: 'already' };
  if (list.length >= FOLLOW_LIMIT) return { list, outcome: 'full' };
  return { list: [item, ...list], outcome: 'added' };
}

export const removeFollow = (list: FollowItem[], t: FollowTarget) => list.filter((i) => !sameTarget(i, t));

/** Where a followed item leads: its reader, or the register or search with it set. */
export function followLink(t: FollowTarget): string {
  const v = encodeURIComponent(t.value);
  switch (t.kind) {
    case 'doc': return `/documents/${v}`;
    case 'dutyType': return `/obligations?type=${v}`;
    case 'who': return `/obligations?who=${v}`;
    case 'term': return `/search?q=${v}`;
  }
}

/** A theme's label, as its Follow button reads: "Board approval duties", "CCO duties", ""outsourcing"". */
export function themeLabel(kind: Exclude<FollowKind, 'doc'>, value: string): string {
  if (kind === 'dutyType') return `${dutyTypeLabel(value)} duties`;
  if (kind === 'who') return `${FUNCTION_LABEL[value as DutyFunction]?.short ?? value} duties`;
  return `"${value}"`;
}

/** What a theme matched on, for the "You follow" rows: "duty type Board approval". */
export function matchedOnText(t: FollowTarget): string | undefined {
  if (t.kind === 'dutyType') return `duty type ${dutyTypeLabel(t.value)}`;
  if (t.kind === 'who') return `who ${FUNCTION_LABEL[t.value as DutyFunction]?.short ?? t.value}`;
  if (t.kind === 'term') return `search term "${t.value}"`;
  return undefined;
}

const has = (text: string | undefined, term: string) => !!text && text.toLowerCase().includes(term);

/** Whether a duty belongs to a followed theme. Documents are followed by code, not through their duties. */
export function obligationMatches(t: FollowTarget, o: Obligation): boolean {
  switch (t.kind) {
    case 'dutyType': return o.dutyType === t.value;
    case 'who': return !!o.functions?.includes(t.value as DutyFunction);
    case 'term': { const term = t.value.toLowerCase(); return has(o.title, term) || has(o.plain, term); }
    default: return false;
  }
}

const docMatchesTerm = (term: string, d: DocumentSummary) => has(d.title, term) || has(d.shortTitle, term);

/** One line under a followed item: "Amended 22 Dec 2026: {title}". */
export type FollowRow = { key: string; word: string; at: string; title: string; to: string };
export type FollowNews = { item: FollowItem; rows: FollowRow[] };

const CHANGE_WORDS: Record<Exclude<ChangeKind, 'reviewed'>, string> = { added: 'New', changed: 'Amended', retired: 'Dropped' };

const obligationPath = (documentCode: string, code: string) =>
  `/documents/${encodeURIComponent(documentCode)}?tab=obligations#ob-${encodeURIComponent(code)}`;

/** "Amended 22 Dec 2026" */
export const rowWhen = (r: Pick<FollowRow, 'word' | 'at'>) => `${r.word} ${fmtInstant(r.at)}`;

type Sources = { changes: SiteChange[]; newDocs: DocumentSummary[]; obligations: Obligation[] };

/**
 * What is new for each followed item, newest first: register changes to a followed document's duties or to duties of a
 * followed theme, and new documents that are followed or hold such duties. Reviews are not changes. A theme can only
 * be matched on duties the page has loaded.
 */
export function followedNews(items: FollowItem[], { changes, newDocs, obligations }: Sources): FollowNews[] {
  const counted = changes.filter((c) => c.kind !== 'reviewed');
  const dated = newDocs.filter((d) => !!d.addedAt);
  return items.map((item) => {
    const term = item.kind === 'term' ? item.value.toLowerCase() : '';
    // A theme's duties, worked out once per item: the register has about 19,000.
    const duties = item.kind === 'doc' ? [] : obligations.filter((o) => obligationMatches(item, o));
    const codes = new Set(duties.map((o) => o.code));
    const docs = new Set(duties.map((o) => o.documentCode));
    const changeMatches = (c: SiteChange) => (item.kind === 'doc' ? c.documentCode === item.value
      : codes.has(c.obligationCode) || (!!term && has(c.obligationTitle, term)));
    const docMatches = (d: DocumentSummary) => (item.kind === 'doc' ? d.code === item.value
      : docs.has(d.code) || (!!term && docMatchesTerm(term, d)));
    const rows: FollowRow[] = [
      ...counted.filter(changeMatches).map((c) => ({
        key: `c-${c.obligationCode}-${c.kind}-${c.changedAt}`, word: CHANGE_WORDS[c.kind as keyof typeof CHANGE_WORDS],
        at: c.changedAt, title: c.obligationTitle, to: obligationPath(c.documentCode, c.obligationCode) })),
      ...dated.filter(docMatches).map((d) => ({
        key: `d-${d.code}`, word: 'New', at: d.addedAt!, title: d.shortTitle ?? d.title, to: `/documents/${encodeURIComponent(d.code)}` })),
    ].sort((x, y) => y.at.localeCompare(x.at) || x.key.localeCompare(y.key));
    return { item, rows };
  });
}

/** "3 changes for 2 things you follow since 15 Dec 2026.", or that nothing is new. */
export function youFollowIntro(news: FollowNews[], sinceText: string): string {
  const total = news.reduce((n, x) => n + x.rows.length, 0);
  const things = news.filter((x) => x.rows.length > 0).length;
  if (total === 0) return `Nothing new for what you follow since ${sinceText}.`;
  return `${total} ${total === 1 ? 'change' : 'changes'} for ${things} ${things === 1 ? 'thing' : 'things'} you follow since ${sinceText}.`;
}
