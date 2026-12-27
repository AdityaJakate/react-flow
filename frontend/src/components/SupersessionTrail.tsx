import { Link } from 'react-router-dom';
import { daysFromToday, fmtDate } from '../api/format';
import type { DocumentSummary, StatusKind } from '../api/types';

type Doc = Pick<DocumentSummary, 'statusKind' | 'live' | 'endedBy' | 'endedOn' | 'endedNote' | 'endedSourceUrl'>;

const ENDED: Partial<Record<StatusKind, string>> = { SUPERSEDED: 'Superseded', REPEALED: 'Repealed', WITHDRAWN: 'Withdrawn' };

const lowerFirst = (s: string) => s.charAt(0).toLowerCase() + s.slice(1);
const stripStop = (s: string) => s.replace(/[.\s]+$/, '');

function DocLink({ doc }: { doc: NonNullable<Doc['endedBy']> }) {
  return <Link to={`/documents/${doc.code}`}><strong>{doc.title}</strong></Link>;
}

/**
 * One line under a document's title saying what ended it: "Superseded by … on 1 Apr 2026.",
 * or, for a document still in force with an end already set, when it ends. Nothing otherwise.
 * Dates and documents the server doesn't know are left out, never guessed.
 */
export function SupersessionTrail({ doc, today = new Date() }: { doc: Doc; today?: Date }) {
  const word = ENDED[doc.statusKind];
  if (!word) {
    if (!doc.live || !doc.endedOn || daysFromToday(doc.endedOn, today) <= 0) return null;
    return (
      <p className="row-meta trail">
        <span>Ends on {fmtDate(doc.endedOn)}{doc.endedBy && <> under <DocLink doc={doc.endedBy} /></>}.</span>
      </p>
    );
  }
  const note = !doc.endedBy && doc.endedNote ? stripStop(doc.endedNote) : undefined;
  return (
    <p className="row-meta trail">
      <span>
        {word}
        {doc.endedBy && <> by <DocLink doc={doc.endedBy} /></>}
        {doc.endedOn && <> on {fmtDate(doc.endedOn)}</>}
        {note ? `: ${lowerFirst(note)}.` : '.'}
        {doc.endedSourceUrl && <>{' '}
          <a href={doc.endedSourceUrl} target="_blank" rel="noopener noreferrer">
            {doc.statusKind === 'WITHDRAWN' ? "See RBI's list" : "See RBI's page"}<span className="sr-only"> (opens RBI's website)</span>
          </a></>}
      </span>
    </p>
  );
}
