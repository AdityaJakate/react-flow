import type { DefinedTermRef, DutyChecks } from '../../api/types';
import { DefinedTerm } from '../definitions/DefinedTerm';
import { termRanges } from '../definitions/definitions';
import { Badge, Icon, type IconName, type Tone } from '../../components/ui';
import { checkChips, otherProblems, segments, type ChipState, type Range, type Segment } from './checks';

const LOOK: Record<ChipState, { tone: Tone; icon: IconName }> = {
  pass: { tone: 'green', icon: 'checkCircle' },
  fail: { tone: 'amber', icon: 'x' },
  unknown: { tone: 'neutral', icon: 'help' },
};

/** The automatic checks on a duty, one chip each, with any problem they don't already say. Nothing for older servers. */
export function CheckRow({ checks }: { checks?: DutyChecks }) {
  const chips = checkChips(checks);
  const more = otherProblems(checks);
  if (chips.length === 0 && more.length === 0) return null;
  return (
    <div className="check-row-wrap">
      <ul className="check-row" aria-label="Automatic checks">
        {chips.map((c) => (
          <li key={c.key}>
            <Badge tone={LOOK[c.state].tone} pill className="badge-wrap">
              <Icon name={LOOK[c.state].icon} size={12} />{c.text}{c.detail && <span className="check-detail"> ({c.detail})</span>}
            </Badge>
          </li>
        ))}
      </ul>
      {more.length > 0 && <ul className="bullets small">{more.map((p) => <li key={p}>{p}</li>)}</ul>}
    </div>
  );
}

/** RBI's text with the quoted sentence and the meaning words marked, and its defined terms as buttons (each once). */
export function MarkedText({ text, quote, terms }: { text: string; quote?: Range; terms?: DefinedTermRef[] }) {
  // Runs in the quoted span go in one mark, so it reads as one sentence.
  const groups: { quoted: boolean; parts: Segment[] }[] = [];
  for (const s of segments(text, quote, termRanges(text, terms))) {
    const last = groups[groups.length - 1];
    if (last && last.quoted === s.quoted) last.parts.push(s);
    else groups.push({ quoted: s.quoted, parts: [s] });
  }
  const words = (parts: Segment[]) => parts.map((s, i) => (s.term ? <DefinedTerm key={i} term={s.term} label={s.text} />
    : s.meaning ? <mark key={i} className="meaning-word">{s.text}</mark> : s.text));
  return (
    <p className="para-text">
      {groups.map((g, i) => (g.quoted ? <mark key={i} className="quote-span">{words(g.parts)}</mark> : <span key={i}>{words(g.parts)}</span>))}
    </p>
  );
}
