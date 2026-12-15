import type { DocumentSummary } from '../api/types';
import { Badge, LinkButton, typeTone } from './ui';

/** Small pieces about a document that several pages reuse. */
export function TypeBadge({ type }: { type: string }) {
  return <Badge tone={typeTone(type)}>{type}</Badge>;
}

export function AppliesBadge({ doc }: { doc: Pick<DocumentSummary, 'applies' | 'reason'> }) {
  return doc.applies ? <Badge tone="green" title={doc.reason}>Applies to you</Badge> : <Badge title={doc.reason}>Not for you</Badge>;
}

export function ViewButton({ code }: { code: string }) {
  return <LinkButton to={`/documents/${code}`} size="sm" icon="eye" aria-label="View document">View</LinkButton>;
}

export function RbiButton({ url, label = 'RBI website' }: { url?: string; label?: string }) {
  if (!url) return null;
  return <LinkButton to={url} size="sm" variant="ghost" icon="external">{label}</LinkButton>;
}
