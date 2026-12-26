import type { DocumentSummary } from '../api/types';
import { countClick } from '../features/activity/activity';
import { Badge, LinkButton, typeTone } from './ui';

/** The reader's tabs, also named in the editors' click summary. */
export const READER_TABS = {
  full: 'Full document', summary: 'Summary', obligations: 'Obligations', penalties: 'Penalties', linked: 'Linked documents', compare: 'Compare versions',
};

/** Small pieces about a document that several pages reuse. */
export function TypeBadge({ type }: { type: string }) {
  return <Badge tone={typeTone(type)}>{type}</Badge>;
}

export function AppliesBadge({ doc }: { doc: Pick<DocumentSummary, 'applies' | 'reason'> }) {
  return doc.applies ? <Badge tone="green" title={doc.reason}>Applies to you</Badge> : <Badge title={doc.reason}>Not for you</Badge>;
}

export function ViewButton({ code }: { code: string }) {
  return <LinkButton to={`/documents/${code}`} size="sm" variant="primary" icon="eye" aria-label="View document">View</LinkButton>;
}

export function RbiButton({ url, code, label = 'RBI website' }: { url?: string; code: string; label?: string }) {
  if (!url) return null;
  return <LinkButton to={url} size="sm" icon="external" onClick={() => countClick('OPEN_RBI', code)}>{label}</LinkButton>;
}
