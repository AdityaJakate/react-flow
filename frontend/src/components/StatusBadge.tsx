import type { DocumentSummary, StatusKind } from '../api/types';
import { Badge, type Tone } from './ui';

/** How the status list is grouped for filtering and sorting, in sort order. */
export const STATUS_GROUPS = { in_force: 'In force', coming: 'Coming into force', draft: 'Draft', ended: 'Ended' } as const;
export type StatusGroup = keyof typeof STATUS_GROUPS;

const KINDS: Record<StatusKind, { tone: Tone; group: StatusGroup }> = {
  IN_FORCE: { tone: 'green', group: 'in_force' },
  AMENDED: { tone: 'green', group: 'in_force' },
  PARTLY_IN_FORCE: { tone: 'green', group: 'in_force' },
  ISSUED: { tone: 'blue', group: 'in_force' },
  IN_FORCE_FROM: { tone: 'blue', group: 'coming' },
  DRAFT: { tone: 'amber', group: 'draft' },
  SUPERSEDED: { tone: 'neutral', group: 'ended' },
  REPEALED: { tone: 'neutral', group: 'ended' },
  WITHDRAWN: { tone: 'neutral', group: 'ended' },
};

export const statusTone = (kind: StatusKind): Tone => KINDS[kind]?.tone ?? 'neutral';
export const statusGroup = (kind: StatusKind): StatusGroup => KINDS[kind]?.group ?? 'in_force';
export const isEnded = (kind: StatusKind) => statusGroup(kind) === 'ended';
/** Documents in force first, then those coming into force, drafts, and ended ones last. */
export const statusRank = (kind: StatusKind) => Object.keys(STATUS_GROUPS).indexOf(statusGroup(kind));

/**
 * The editors' note, where it adds something. Left out for ended documents, where an old note
 * such as "Latest on RBI's list" would contradict the status.
 */
export function statusNoteShown(doc: Pick<DocumentSummary, 'status' | 'statusKind' | 'statusNote'>): string | undefined {
  const note = doc.statusNote?.trim();
  if (!note || isEnded(doc.statusKind) || note.toLowerCase() === doc.status.toLowerCase()) return undefined;
  return note;
}

/** The document's status as the server worked it out. The words are always shown; the colour only repeats them. */
export function StatusBadge({ status, statusKind }: { status: string; statusKind: StatusKind }) {
  return <Badge tone={statusTone(statusKind)}>{status}</Badge>;
}
