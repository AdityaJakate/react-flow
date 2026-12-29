import { readableAddress } from '../../api/format';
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
 * Where the defined terms are in a text, whole words only and in any case, each term once: its first use. A term
 * already in `used` (an earlier part of the same paragraph) is skipped, and the ones found are added to it. The term
 * in quote marks is RBI defining it ('"Board" means …'), so that one is left plain. Ranges never overlap.
 */
export function termRanges(text: string, terms?: DefinedTermRef[], used: Set<string> = new Set()): TermRange[] {
  const out: TermRange[] = [];
  for (const term of usableTerms(terms)) {
    const key = term.term.trim().toLowerCase();
    if (used.has(key)) continue;
    const re = new RegExp(`(?<![\\p{L}\\p{N}])${escape(term.term.trim()).replace(/\s+/g, '\\s+')}(?![\\p{L}\\p{N}])`, 'giu');
    for (const m of text.matchAll(re)) {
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

/** "RBI's definition, Ch I, 3(1)(iv)" */
export const definitionHeading = (t: DefinedTermRef) => {
  const where = readableAddress(t.address);
  return where ? `RBI's definition, ${/^\d/.test(where) ? `para ${where}` : where}` : "RBI's definition";
};

/** The terms endpoint answers with a list, or with { terms }; anything else is none. */
export function termsOf(answer: unknown): DefinedTermRef[] {
  const list = Array.isArray(answer) ? answer : (answer as { terms?: unknown } | undefined)?.terms;
  return Array.isArray(list) ? list.filter((t): t is DefinedTermRef => !!t && typeof t.term === 'string' && typeof t.text === 'string') : [];
}
