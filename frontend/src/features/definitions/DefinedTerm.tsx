import { useCallback, useId, useRef, useState } from 'react';
import type { DefinedTermRef } from '../../api/types';
import { useDismiss } from '../../hooks/useDismiss';
import { definitionHeading, definitionText, termPieces, termRanges, type TermPiece } from './definitions';

/**
 * A defined term in RBI's text: a real button that opens its definition beside it. Escape or a press outside closes it;
 * Escape and Close give the keyboard back to the term. `label`: the words shown, when not the term as RBI defines it.
 */
export function DefinedTerm({ term, label }: { term: DefinedTermRef; label?: string }) {
  const [open, setOpen] = useState(false);
  const wrap = useRef<HTMLSpanElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const id = useId();
  const close = useCallback((back = true) => { setOpen(false); if (back) button.current?.focus(); }, []);
  const dismiss = useCallback((how: 'escape' | 'outside') => close(how === 'escape'), [close]);
  useDismiss(wrap, open, dismiss);
  return (
    <span className="term-wrap" ref={wrap}>
      <button ref={button} type="button" className="term-button" aria-expanded={open} aria-controls={id}
              aria-label={`${label ?? term.term}: show RBI's definition`} onClick={() => setOpen((o) => !o)}>{label ?? term.term}</button>
      {open && (
        <span id={id} className="term-popover" role="group" aria-label={`Definition of ${term.term}`}>
          <span className="term-popover-head">{definitionHeading(term)}</span>
          <span className="term-popover-text"><strong>{term.term}</strong>: {definitionText(term)}</span>
          <button type="button" className="text-btn small" onClick={() => close()}>Close</button>
        </span>
      )}
    </span>
  );
}

/** Runs of text already cut into plain words and defined terms (see `paragraphTermPieces`), the terms as buttons. */
export function TermPieces({ pieces }: { pieces: TermPiece[] }) {
  return <>{pieces.map((p, i) => (p.term ? <DefinedTerm key={i} term={p.term} label={p.text} /> : p.text))}</>;
}

/** A run of RBI's text with its defined terms as buttons, each term once. */
export function TermText({ text, terms }: { text: string; terms?: DefinedTermRef[] }) {
  if (!terms?.length) return <>{text}</>;
  return <TermPieces pieces={termPieces(text, termRanges(text, terms))} />;
}

/** "Depends on: Board (Ch I, 3(1)(iv)), …": the terms a duty uses, each opening its definition. */
export function DependsOn({ terms }: { terms?: DefinedTermRef[] }) {
  if (!terms?.length) return null;
  return (
    <div className="depends-on small">
      <span className="muted">Depends on: </span>
      <ul className="depends-on-list" aria-label="Defined terms this duty depends on">
        {terms.map((t) => <li key={t.term}><DefinedTerm term={t} /></li>)}
      </ul>
    </div>
  );
}
