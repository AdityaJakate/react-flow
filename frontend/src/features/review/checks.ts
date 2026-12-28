import type { ReviewItem } from '../../api/admin';
import type { DutyChecks } from '../../api/types';

export type CheckKey = 'sentenceFound' | 'factsMatch' | 'meaningKept' | 'dueRead';
export type ChipState = 'pass' | 'fail' | 'unknown';
export type CheckChip = { key: CheckKey | 'unknown'; state: ChipState; text: string; detail?: string; /** The server's problem line the chip says. */ uses?: string };

export const CANT_CHECK_TEXT = "Can't check: RBI's text isn't stored";

const CHECKS: { key: CheckKey; pass: string; fail: string; short: string }[] = [
  { key: 'sentenceFound', pass: 'Exact sentence found', fail: 'Exact sentence not found', short: 'exact sentence' },
  { key: 'factsMatch', pass: 'Numbers and dates match', fail: "Numbers and dates don't match", short: 'numbers and dates' },
  { key: 'meaningKept', pass: 'Meaning words kept', fail: 'Meaning word dropped', short: 'meaning words' },
  { key: 'dueRead', pass: 'Due rule read', fail: 'Due rule not read', short: 'due rule' },
];

/** How the server words a figure that isn't in the cited text: "Not in RBI's text: 21 days, ₹1 crore". */
const FIGURES_PREFIX = "Not in RBI's text: ";
/** "Meaning word dropped: provided that", "Meaning flipped: shall became may". */
const MEANING_PROBLEM = /^meaning (word dropped|flipped)\b/i;
const sameLine = (a: string, b: string) => a.replace(/\.$/, '') === b.replace(/\.$/, '');

function failChip(key: CheckKey, fail: string, c: DutyChecks): CheckChip {
  const problems = c.problems ?? [];
  if (key === 'factsMatch') {
    if (c.mismatchedFacts?.length) return { key, state: 'fail', text: `${fail}: ${c.mismatchedFacts.join(', ')}` };
    const line = problems.find((p) => p.startsWith(FIGURES_PREFIX));
    if (line) return { key, state: 'fail', text: `${fail}: ${line.slice(FIGURES_PREFIX.length)}`, uses: line };
  }
  if (key === 'meaningKept') {
    if (c.meaningWordsDropped?.length) return { key, state: 'fail', text: `${fail}: ${c.meaningWordsDropped.join(', ')}` };
    const line = problems.find((p) => MEANING_PROBLEM.test(p));
    if (line) return { key, state: 'fail', text: line, uses: line };
  }
  return { key, state: 'fail', text: fail };
}

/**
 * One chip per check that ran, passed or failed, and one "Can't check" chip for those that couldn't run (null), naming
 * them when only some couldn't. A check the server didn't send (undefined) is left out.
 */
export function checkChips(c?: DutyChecks): CheckChip[] {
  if (!c) return [];
  const chips: CheckChip[] = [];
  const unknown: string[] = [];
  for (const { key, pass, fail, short } of CHECKS) {
    const v = c[key];
    if (v === undefined) continue;
    if (v === null) { unknown.push(short); continue; }
    chips.push(v ? { key, state: 'pass', text: pass } : failChip(key, fail, c));
  }
  if (unknown.length) {
    const uses = c.problems?.find((p) => sameLine(p, CANT_CHECK_TEXT));
    chips.push({ key: 'unknown', state: 'unknown', text: CANT_CHECK_TEXT, detail: chips.length ? unknown.join(', ') : undefined, uses });
  }
  return chips;
}

/** Problems the chips don't already say. */
export function otherProblems(c?: DutyChecks): string[] {
  if (!c?.problems?.length) return [];
  const said = checkChips(c).map((x) => x.uses).filter(Boolean);
  return c.problems.filter((p) => !said.includes(p));
}

/** Words whose direction matters, longest first so "shall not" wins over "shall". As the server's MeaningWords lists them. */
export const MEANING_WORDS = [
  'not less than', 'not more than', 'notwithstanding', 'provided that', 'subject to', 'shall not', 'must not', 'should not',
  'at least', 'at most', 'up to', 'shall', 'must', 'should', 'may', 'except', 'unless', 'only',
];

const MEANING_RE = new RegExp(`\\b(${MEANING_WORDS.map((w) => w.replace(/ /g, '\\s+')).join('|')})\\b`, 'gi');

export type Range = [number, number];

/** Where each meaning word is in a text, in order. */
export function meaningWordRanges(text: string): Range[] {
  return [...text.matchAll(MEANING_RE)].map((m) => [m.index!, m.index! + m[0].length]);
}

const ROMAN = /^(?:chapter|ch\.?)\s*([ivxlcdm]+|\d+)\b/i;

/** "IV/2", "Ch IV, 2", "IV-2", "Para 5.1" and "2" as { chapter, no } in lower case; chapter absent when not given. */
export function parseAddress(address: string): { chapter?: string; no: string } {
  const a = address.trim().replace(/^para(graph)?\s+/i, '');
  const m = a.match(/^(?:(?:chapter|ch\.?)\s*)?([ivxlcdm]+|\d+)\s*(?:\/|,|-|–)\s*(?:para(?:graph)?\s+)?(.+)$/i);
  if (m && (/^[ivxlcdm]+$/i.test(m[1]) || /^(chapter|ch)/i.test(a))) return { chapter: m[1].toLowerCase(), no: m[2].trim().toLowerCase() };
  return { no: a.toLowerCase() };
}

/** "Chapter IV" or "IV" as "iv". */
const chapterKey = (chapter?: string) => {
  if (!chapter) return undefined;
  const m = chapter.trim().match(ROMAN);
  return (m ? m[1] : chapter.trim()).toLowerCase();
};

const withoutClauses = (no: string) => no.replace(/\s*\(.*$/, '');

/** Whether a stored paragraph is the one an address names. A bare number names it in any chapter. */
export function paragraphMatches(address: string, p: { no: string; chapter?: string }): boolean {
  const want = parseAddress(address);
  const no = p.no.toLowerCase();
  const sameNo = want.no === no || withoutClauses(want.no) === no;
  if (!sameNo) return false;
  if (!want.chapter) return true;
  const have = chapterKey(p.chapter);
  return !have || have === want.chapter;
}

const squash = (s: string) => s.replace(/\s+/g, ' ').trim();

type Quoted = Pick<ReviewItem, 'storedQuote' | 'quoteStart' | 'quoteEnd' | 'quotePara'>;

/**
 * Where the quoted sentence is in one of the duty's stored paragraphs: the server's offsets when they fit that
 * paragraph (and give the stored quote, when there is one), else the stored quote found word for word.
 */
export function quoteRange(item: Quoted, p: { no: string; chapter?: string; text: string }, only: boolean): Range | undefined {
  const { quoteStart: s, quoteEnd: e, storedQuote } = item;
  const named = item.quotePara ? paragraphMatches(item.quotePara, p) : only;
  if (named && Number.isInteger(s) && Number.isInteger(e) && s! >= 0 && s! < e! && e! <= p.text.length) {
    if (!storedQuote || squash(p.text.slice(s, e)) === squash(storedQuote)) return [s!, e!];
  }
  if (!storedQuote || (item.quotePara && !named)) return undefined;
  const at = p.text.indexOf(storedQuote);
  return at >= 0 ? [at, at + storedQuote.length] : undefined;
}

/** The sentence inside the stored quote, when the server placed the offsets in the quote itself. */
export function storedQuoteRange(item: Pick<ReviewItem, 'storedQuote' | 'quoteStart' | 'quoteEnd' | 'quoteAnchor'>): Range | undefined {
  const { storedQuote: q, quoteStart: s, quoteEnd: e } = item;
  if (item.quoteAnchor !== 'stored_quote' || !q || !Number.isInteger(s) || !Number.isInteger(e)) return undefined;
  return s! >= 0 && s! < e! && e! <= q.length ? [s!, e!] : undefined;
}

export type Segment = { text: string; quoted: boolean; meaning: boolean };

/** Cuts a text into runs that are or aren't in the quoted span and are or aren't a meaning word. */
export function segments(text: string, quote?: Range): Segment[] {
  const cuts = new Set<number>([0, text.length]);
  const words = meaningWordRanges(text);
  for (const [a, b] of words) { cuts.add(a); cuts.add(b); }
  if (quote) { cuts.add(quote[0]); cuts.add(quote[1]); }
  const points = [...cuts].sort((a, b) => a - b);
  const out: Segment[] = [];
  for (let i = 0; i < points.length - 1; i++) {
    const [a, b] = [points[i], points[i + 1]];
    if (a === b) continue;
    const quoted = !!quote && a >= quote[0] && b <= quote[1];
    const meaning = words.some(([x, y]) => a >= x && b <= y);
    const last = out[out.length - 1];
    if (last && last.quoted === quoted && last.meaning === meaning) last.text += text.slice(a, b);
    else out.push({ text: text.slice(a, b), quoted, meaning });
  }
  return out;
}
