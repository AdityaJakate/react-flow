import type { DependencyCount, DocumentDependencies, DocumentLinkRef } from '../../api/admin';
import { countOf } from '../../api/format';

/** The words for one and for many of each kind the server counts. A key not listed uses the server's label. */
const WORDS: Record<string, [one: string, many: string]> = {
  versions: ['version', 'versions'],
  chapters: ['chapter', 'chapters'],
  paragraphs: ['paragraph', 'paragraphs'],
  duties: ['duty', 'duties'],
  reports: ['reader report', 'reader reports'],
  changes: ['register change entry', 'register change entries'],
  returnLinks: ['link from its duties to an RBI return', 'links from its duties to RBI returns'],
  faqLinks: ['FAQ link', 'FAQ links'],
  comparisons: ['comparison', 'comparisons'],
  comparisonRows: ['comparison row', 'comparison rows'],
  documentLinks: ['link to or from another document', 'links to and from other documents'],
  penalties: ['penalty', 'penalties'],
  inboxItems: ['inbox item', 'inbox items'],
  endedDocuments: ['document it ended', 'documents it ended'],
  retiredDuties: ['duty of another document it retired', 'duties of other documents it retired'],
  crosswalkRows: ['old circular pointing to it', 'old circulars pointing to it'],
  returnDueRules: ['return due rule citing it', 'return due rules citing it'],
  clicks: ['click counted', 'clicks counted'],
  auditEntries: ['edit log entry', 'edit log entries'],
};

/** "1 duty", "45 duties". */
export function dependencyText({ key, label, count }: DependencyCount): string {
  const [one, many] = WORDS[key] ?? [label, label];
  return countOf(count, one, many);
}

/** Up to `max` counts in words, then "and 2 more". */
export function countsText(counts: DependencyCount[], max = 6): string {
  const shown = counts.slice(0, max).map(dependencyText);
  const more = counts.length - shown.length;
  return more > 0 ? `${shown.join(', ')} and ${more} more` : shown.join(', ');
}

export type DeleteGroupKey = 'removed' | 'unlinked' | 'kept';
export type CountGroup = { key: DeleteGroupKey; counts: DependencyCount[] };

/**
 * The name of each group, the one place they are worded: on the Dependencies card, which says what a delete would do,
 * and in the delete question.
 */
export const DELETE_GROUP_LABELS: Record<'card' | 'confirm', Record<DeleteGroupKey, string>> = {
  card: { removed: 'Deleting this removes', unlinked: 'Kept but unlinked', kept: 'Kept' },
  confirm: { removed: 'Goes with it', unlinked: 'Kept but unlinked', kept: 'Kept' },
};

/** What a delete does: what goes with the document, what stays pointing nowhere, what stays as it is. Empty groups are left out. */
export function deleteGroups(d: Pick<DocumentDependencies, 'removedWithIt' | 'unlinked' | 'keptCounts'>): CountGroup[] {
  const groups: CountGroup[] = [
    { key: 'removed', counts: d.removedWithIt },
    { key: 'unlinked', counts: d.unlinked },
    { key: 'kept', counts: d.keptCounts },
  ];
  return groups.filter((g) => g.counts.length > 0);
}

export type LinkGroup = { label: string; links: DocumentLinkRef[] };

const isChanges = (l: DocumentLinkRef) => l.relation.toLowerCase() === 'changes';

/** Links to and from other documents: what it changes, what changes it, then every other link. */
export function linkGroups(links: DocumentLinkRef[]): LinkGroup[] {
  return [
    { label: 'Changes', links: links.filter((l) => isChanges(l) && l.direction === 'out') },
    { label: 'Changed by', links: links.filter((l) => isChanges(l) && l.direction === 'in') },
    { label: 'Other links', links: links.filter((l) => !isChanges(l)) },
  ].filter((g) => g.links.length > 0);
}

/** "Refers to", or "Refers to this one" for a link from another document. */
export const relationText = (l: DocumentLinkRef) => (l.direction === 'in' ? `${l.relation} this one` : l.relation);

export const dependencyKeys = { of: (code: string) => ['doc-deps', code] as const };
