import { expect, it } from 'vitest';
import { definitionHeading, definitionText, paragraphTermPieces, termPieces, termRanges, termsOf, usableTerms } from './definitions';
import type { DefinedTermRef } from '../../api/types';

// Addresses as the server sends them, in reader form.
const BOARD = { term: 'Board', address: 'Ch I, 3(1)(iv)', text: 'Board means the Board of Directors of the regulated entity.' };
const RE = { term: 'Regulated Entity', address: 'Ch I, 3(1)(xii)', text: 'Regulated Entity means a bank or an NBFC.' };
const NBFC = { term: 'NBFC', text: 'NBFC means a non-banking financial company.' };

it('finds each term once, as a whole word, plurals counting, longest first', () => {
  const text = 'Every regulated entity shall place it before its Board. The Board shall review it. NBFCs file returns.';
  const ranges = termRanges(text, [BOARD, RE, NBFC]);
  expect(ranges.map((r) => text.slice(r.start, r.end))).toEqual(['regulated entity', 'Board', 'NBFCs']);
  expect(ranges.map((r) => r.term.term)).toEqual(['Regulated Entity', 'Board', 'NBFC']);
});

it('matches as the server links duties to terms: a one-word term only as RBI spells it, a phrase or acronym in any case', () => {
  const words = (text: string, terms: DefinedTermRef[] = [BOARD]) => termRanges(text, terms).map((r) => text.slice(r.start, r.end));
  expect(words('A board of trade shall be told.')).toEqual([]);
  expect(words('The Boards shall meet.')).toEqual(['Boards']);
  expect(words('Its Boardroom shall be open.')).toEqual([]);
  expect(words('Every Regulated-Entity shall act.', [RE])).toEqual(['Regulated-Entity']);
  expect(words('Each nbfc shall file.', [NBFC])).toEqual(['nbfc']);
  const company = { term: 'Company', text: 'Company means …' };
  expect(words('Such Companies shall file.', [company])).toEqual(['Companies']);
  const lower = { term: 'branch', text: 'branch means …' };
  expect(words('Branch offices and each branch shall report.', [lower])).toEqual(['Branch']);
});

it('leaves the defining use in quote marks plain, and marks the next use', () => {
  const text = '"Board" means the Board of Directors.';
  const [r] = termRanges(text, [BOARD]);
  expect(r.start).toBe(text.indexOf('the Board') + 4);
});

it('never overlaps terms, and skips the terms an earlier part of the paragraph already marked', () => {
  const upper = { term: 'Upper Layer NBFC', text: 'An NBFC in the Upper Layer.' };
  const text = 'An Upper Layer NBFC shall …';
  expect(termRanges(text, [NBFC, upper]).map((r) => r.term.term)).toEqual(['Upper Layer NBFC']);
  const used = new Set<string>();
  expect(termRanges('The Board shall meet.', [BOARD], used)).toHaveLength(1);
  expect(termRanges('The Board shall report.', [BOARD], used)).toEqual([]);
});

it("marks each term once across a paragraph's parts, the same however often it is worked out", () => {
  const parts = ['The Board shall approve it.', 'The Board shall review it.'];
  const once = paragraphTermPieces(parts, [BOARD]);
  expect(once.map((p) => p.filter((x) => x.term).length)).toEqual([1, 0]);
  expect(paragraphTermPieces(parts, [BOARD])).toEqual(once);
  expect(paragraphTermPieces(parts, [])).toEqual([[{ text: parts[0] }], [{ text: parts[1] }]]);
});

it('cuts a text into plain runs and terms', () => {
  const text = 'Its Board shall act.';
  expect(termPieces(text, termRanges(text, [BOARD]))).toEqual([{ text: 'Its ' }, { text: 'Board', term: BOARD }, { text: ' shall act.' }]);
  expect(termPieces('No terms', [])).toEqual([{ text: 'No terms' }]);
});

it('drops repeated and empty terms', () => {
  expect(usableTerms([BOARD, { ...BOARD, term: 'board' }, { term: ' ', text: 'x' }]).map((t) => t.term)).toEqual(['Board']);
});

it('says where a definition is and when the server cut it', () => {
  expect(definitionHeading(BOARD)).toBe("RBI's definition, Ch I, 3(1)(iv)");
  expect(definitionHeading({ term: 'X', address: 'Para 3(1)(ii) footnote', text: '' })).toBe("RBI's definition, para 3(1)(ii) footnote");
  expect(definitionHeading({ term: 'X', address: '2.1', text: '' })).toBe("RBI's definition, para 2.1");
  expect(definitionHeading(NBFC)).toBe("RBI's definition");
  expect(definitionText({ term: 'X', text: 'a'.repeat(300) })).toBe(`${'a'.repeat(300)}…`);
  expect(definitionText(BOARD)).toBe(BOARD.text);
});

it('reads the terms endpoint\'s list, dropping anything that is not a term', () => {
  expect(termsOf([BOARD])).toEqual([BOARD]);
  expect(termsOf([RE, { term: 1 }] as never)).toEqual([RE]);
  expect(termsOf(undefined)).toEqual([]);
});
