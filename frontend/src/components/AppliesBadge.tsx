import type { DocumentSummary, Match, MatchReason } from '../api/types';
import { Badge, type Tone } from './ui';

type Matchable = Pick<DocumentSummary, 'applies' | 'match' | 'reason'>;

/** The three-way match, read from `applies` when the server sends nothing more. */
export const matchOf = (doc: Pick<DocumentSummary, 'applies' | 'match'>): Match => doc.match ?? (doc.applies ? 'applies' : 'not_matched');

const ORDER: Match[] = ['applies', 'partly', 'not_matched'];
/** Applies first, then partly, then not matched. */
export const matchRank = (doc: Pick<DocumentSummary, 'applies' | 'match'>) => ORDER.indexOf(matchOf(doc));

/**
 * Not matched is never worded as a verdict: a rule that doesn't match your answers may still bind you,
 * if an answer is wrong or the rule is, so the reader is asked to check.
 */
export const MATCH_LOOK: Record<Match, { label: string; tone: Tone; dashed?: boolean; why: string }> = {
  applies: { label: 'Applies to you', tone: 'green', why: 'Why it applies to you' },
  partly: { label: 'Partly applies', tone: 'blue', why: 'Why it only partly applies to you' },
  not_matched: { label: 'Not matched by your answers: check', tone: 'neutral', dashed: true, why: 'Why it may not apply to you' },
};

export function AppliesBadge({ doc }: { doc: Matchable }) {
  const look = MATCH_LOOK[matchOf(doc)];
  // The long "not matched" label may wrap in a narrow table cell rather than spill over the next column.
  return <Badge tone={look.tone} dashed={look.dashed} title={doc.reason} className="badge-wrap">{look.label}</Badge>;
}

const SCOPE_NEEDS: Record<MatchReason['scope'], string> = {
  document: 'The rule needs', chapter: 'Some chapters need', obligation: 'Some duties need',
};

/**
 * One condition of a rule in a sentence: "Matched on What you do: Gold loans." when it matched,
 * else "Layer: you answered Base Layer. The rule needs One of: Middle Layer, Upper Layer."
 */
export function matchReasonText(r: MatchReason): string {
  if (r.met) return `Matched on ${r.question}: ${r.yourAnswer ?? r.ruleNeeds}.`;
  const answer = r.yourAnswer?.trim() ? `you answered ${r.yourAnswer}` : "you didn't answer";
  return `${r.question}: ${answer}. ${SCOPE_NEEDS[r.scope] ?? SCOPE_NEEDS.document} ${r.ruleNeeds}.`;
}

export function MatchReasons({ reasons }: { reasons?: MatchReason[] }) {
  if (!reasons?.length) return null;
  return (
    <ul className="bullets match-reasons">
      {reasons.map((r) => <li key={`${r.scope}-${r.attr}-${r.ruleNeeds}`}>{matchReasonText(r)}</li>)}
    </ul>
  );
}

/** The reader's note on why a document is or isn't matched to your answers. */
export function MatchCallout({ doc }: { doc: Matchable & Pick<DocumentSummary, 'matchReasons'> }) {
  const match = matchOf(doc);
  if (!doc.reason && !doc.matchReasons?.length) return null;
  return (
    <div className={`callout ${match === 'not_matched' ? '' : 'callout-blue'}`}>
      <strong className="callout-title">{MATCH_LOOK[match].why}</strong>
      {doc.reason && <p className="callout-text">{doc.reason}</p>}
      <MatchReasons reasons={doc.matchReasons} />
    </div>
  );
}
