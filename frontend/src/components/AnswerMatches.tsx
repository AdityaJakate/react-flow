import { useState, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import type { DocumentSummary, MatchReason } from '../api/types';
import { AppliesBadge, matchOf, matchRank, matchReasonText } from './AppliesBadge';
import { Card, TextButton } from './ui';

const FIRST = 10;

/** "Matched on: What you do, Gold loans." for a match, or the first condition your answers didn't meet. */
export function answerLine(doc: Pick<DocumentSummary, 'applies' | 'match' | 'reason' | 'matchReasons'>): string {
  const reasons: MatchReason[] = doc.matchReasons ?? [];
  const met = reasons.filter((r) => r.met && r.attr !== 'entityType');
  const failed = reasons.find((r) => !r.met);
  if (matchOf(doc) === 'applies') return met.length ? `Matched on: ${met.map((r) => `${r.question}, ${r.yourAnswer ?? r.ruleNeeds}`).join('; ')}.` : doc.reason ?? '';
  return failed ? matchReasonText(failed) : doc.reason ?? '';
}

/** Not matched only because it is for another entity type: your other answers don't decide it. */
const otherEntityType = (reasons: MatchReason[]) =>
  reasons.some((r) => r.attr === 'entityType' && !r.met) && !reasons.some((r) => r.attr === 'entityType' && r.met);

/**
 * Documents for your entity type whose rule reads more than the type, applies first: these are what your answers decide.
 * A document for another type is left out, even when its rule also asks something you answered.
 */
export function answerMatches(docs: DocumentSummary[]): DocumentSummary[] {
  return docs.filter((d) => {
    const reasons = d.matchReasons ?? [];
    return reasons.some((r) => r.attr !== 'entityType') && !otherEntityType(reasons);
  }).sort((a, b) => matchRank(a) - matchRank(b));
}

/** After saving the profile: which documents your answers matched, and why the others aren't. */
export function AnswerMatches({ documents, footer }: { documents: DocumentSummary[]; footer?: ReactNode }) {
  const [all, setAll] = useState(false);
  const rows = answerMatches(documents);
  return (
    <Card title={<>What your answers match <span className="count">{rows.length}</span></>}>
      {rows.length === 0
        ? <p className="muted">None of the loaded documents depends on these answers. Documents for your entity type apply as a whole.</p>
        : <ul className="rows compact">
            {(all ? rows : rows.slice(0, FIRST)).map((d) => (
              <li key={d.code} className="row">
                <div className="row-main">
                  <div className="row-meta"><AppliesBadge doc={d} /></div>
                  <div className="row-title"><Link to={`/documents/${encodeURIComponent(d.code)}`}>{d.shortTitle ?? d.title}</Link></div>
                  <div className="row-line">{answerLine(d)}</div>
                </div>
              </li>
            ))}
          </ul>}
      {rows.length > FIRST && <p className="small"><TextButton onClick={() => setAll(!all)}>{all ? 'Show fewer' : `Show all ${rows.length}`}</TextButton></p>}
      {footer}
    </Card>
  );
}
