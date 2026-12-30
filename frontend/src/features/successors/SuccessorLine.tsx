import { Link } from 'react-router-dom';
import type { Successor } from '../../api/types';
import { LEAD, needsCode, successorPath, successorText } from './successors';

/**
 * Where a retired duty went: "Carried into FRM-021" (linked to that duty), "Changed in …", "Dropped by RBI on …" or
 * "Where it went isn't known yet". `to`: build the link for another page (an editor's review screen).
 */
export function SuccessorLine({ successor, to, className }: { successor?: Successor | null; to?: (code: string) => string; className?: string }) {
  if (!successor) return null;
  const path = successor.code ? (to ? to(successor.code) : successorPath(successor)) : undefined;
  return (
    <p className={['small successor-line', className].filter(Boolean).join(' ')}>
      {needsCode(successor.kind) && successor.code ? (
        <>
          {LEAD[successor.kind]} {path ? <Link to={path}>{successor.code}</Link> : <span className="mono">{successor.code}</span>}
          {successor.title && <span className="muted"> ({successor.title})</span>}
          {successor.documentTitle && <span className="muted">, {successor.documentTitle}</span>}
        </>
      ) : successorText(successor)}
    </p>
  );
}
