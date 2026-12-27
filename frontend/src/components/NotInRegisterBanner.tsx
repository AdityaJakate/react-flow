import { Link } from 'react-router-dom';
import type { DocumentSummary } from '../api/types';
import { isEnded } from './StatusBadge';

type Doc = Pick<DocumentSummary, 'live' | 'status' | 'statusKind' | 'endedBy'>;

/** Says, above a document's duties, why they are not in the register: it is a draft, or it has ended. */
export function NotInRegisterBanner({ doc }: { doc: Doc }) {
  if (doc.live) return null;
  if (doc.statusKind === 'DRAFT') {
    return <div className="banner">This is a draft. These duties are not in force and are not in your register.</div>;
  }
  if (!isEnded(doc.statusKind)) {
    return <div className="banner">These duties are not in your register.</div>;
  }
  return (
    <div className="banner">
      This document is {doc.status.toLowerCase()}. These duties no longer apply and are not in your register.
      {doc.endedBy && <> See <Link to={`/documents/${doc.endedBy.code}`}>{doc.endedBy.title}</Link>.</>}
    </div>
  );
}
