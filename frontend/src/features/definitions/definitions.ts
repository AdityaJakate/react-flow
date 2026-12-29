import { whereCited } from '../../api/format';
import type { DefinedTermRef } from '../../api/types';

/** Where a defined term is in a text: [start, end) and the term. */
export type TermRange = { start: number; end: number; term: DefinedTermRef };

const escape = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const QUOTES = /["“”‘’'«»]/;

/** One entry per term (the server may repeat one), longest first so "Upper Layer NBFC" wins over "NBFC". */
export function usableTerms(terms?: DefinedTermRef[]): DefinedTermRef[] {
  const seen = new Set<string>();
  return (terms ?? []).filter((t) => {
    const key = t.term?.trim().toLowerCase();
    if (!key || seen.has(key)) return false;
    seen.add(key);
    return true;
  }).sort((a, b) => b.term.length - a.term.length);
}

/**
 * How a term is found, by the same rule the server links duties to terms with (DefinitionParser.uses): whole words,
 * plurals counting ("Boards", "Companies" for "Company"), words of a phrase apart by spaces or hyphens. A one-word term
 * counts only as RBI spells it ("Board", not "board"; a lower-case one may start a sentence with a capital); a phrase
 * or an all-capitals term counts in any case.
 */
export function termPattern(raw: string): RegExp {
  const term = raw.trim();
  const words = term.split(/\s+/);
  const acronym = term === term.toUpperCase() && /[A-Za-z]/.test(term);
  const oneWord = words.length === 1 && !acronym;
  let body = '';
  words.forEach((w, i) => {
    if (i > 0) body += '[\\s\\-]+';
    const last = i === words.length - 1;
    const stem = last && w.length > 2 && w.endsWith('y') && !acronym ? w.slice(0, -1) : w;
    const first = stem.charAt(0);
    body += oneWord && first && first !== first.toUpperCase()
      ? `[${first.toUpperCase()}${first}]${escape(stem.slice(1))}` : escape(stem);
    if (last) body += stem === w ? (w.endsWith('s') ? '' : '(?:s|es)?') : '(?:y|ies)';
  });
  return new RegExp(`(?<![A-Za-z0-9])${body}(?![A-Za-z0-9])`, oneWord ? 'g' : 'gi');
}

/**
 * Where the defined terms are in a text, each term once: its first use, found as `termPattern` says. A term already
 * in `used` (an earlier part of the same paragraph) is skipped, and the ones found are added to it, so pass a set made
 * in the same render. The term in quote marks is RBI defining it ('"Board" means …'), so that one is left plain.
 * Ranges never overlap.
 */
export function termRanges(text: string, terms?: DefinedTermRef[], used: Set<string> = new Set()): TermRange[] {
  const out: TermRange[] = [];
  for (const term of usableTerms(terms)) {
    const key = term.term.trim().toLowerCase();
    if (used.has(key)) continue;
    for (const m of text.matchAll(termPattern(term.term))) {
      const start = m.index!;
      const end = start + m[0].length;
      if (QUOTES.test(text.charAt(start - 1)) && QUOTES.test(text.charAt(end))) continue;
      if (out.some((r) => start < r.end && end > r.start)) continue;
      out.push({ start, end, term });
      used.add(key);
      break;
    }
  }
  return out.sort((a, b) => a.start - b.start);
}

export type TermPiece = { text: string; term?: DefinedTermRef };

/** A text cut into plain runs and defined terms. */
export function termPieces(text: string, ranges: TermRange[]): TermPiece[] {
  const out: TermPiece[] = [];
  let at = 0;
  for (const r of ranges) {
    if (r.start > at) out.push({ text: text.slice(at, r.start) });
    out.push({ text: text.slice(r.start, r.end), term: r.term });
    at = r.end;
  }
  if (at < text.length) out.push({ text: text.slice(at) });
  return out;
}

/** The server sends the first 300 characters; say when the definition goes on. */
export const DEFINITION_CUT = 300;
export const definitionText = (t: DefinedTermRef) => (t.text.length >= DEFINITION_CUT && !/[.…]$/.test(t.text.trim()) ? `${t.text.trim()}…` : t.text.trim());

/** "RBI's definition, para 3(1)(iv)" or "RBI's definition, Ch I, 3(1)(iv)", from the reader-form address. */
export const definitionHeading = (t: DefinedTermRef) => {
  const where = whereCited(t.address);
  return where ? `RBI's definition, ${where}` : "RBI's definition";
};

/**
 * The parts of one paragraph (split at blank lines) cut into plain runs and defined terms, each term once across the
 * parts. Pure: the set of terms marked lives only inside this call, so a render can call it any number of times.
 */
export function paragraphTermPieces(parts: string[], terms?: DefinedTermRef[]): TermPiece[][] {
  const used = new Set<string>();
  return parts.map((t) => (terms?.length ? termPieces(t, termRanges(t, terms, used)) : [{ text: t }]));
}

/** The terms endpoint's list (a plain array), keeping only entries with a term and its text. */
export function termsOf(answer?: DefinedTermRef[]): DefinedTermRef[] {
  return Array.isArray(answer) ? answer.filter((t) => !!t && typeof t.term === 'string' && typeof t.text === 'string') : [];
}
