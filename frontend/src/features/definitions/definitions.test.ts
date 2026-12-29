import { expect, it } from 'vitest';
import { definitionHeading, definitionText, termPieces, termRanges, termsOf, usableTerms } from './definitions';

const BOARD = { term: 'Board', address: 'I/3(1)(iv)', text: 'Board means the Board of Directors of the regulated entity.' };
const RE = { term: 'Regulated Entity', address: 'I/3(1)(xii)', text: 'Regulated Entity means a bank or an NBFC.' };
const NBFC = { term: 'NBFC', text: 'NBFC means a non-banking financial company.' };

it('finds each term once, as a whole word in any case, longest first', () => {
  const text = 'Every regulated entity shall place it before its Board. The Board shall review it. NBFCs file returns.';
  const ranges = termRanges(text, [BOARD, RE, NBFC]);
  expect(ranges.map((r) => text.slice(r.start, r.end))).toEqual(['regulated entity', 'Board']);
  expect(ranges.map((r) => r.term.term)).toEqual(['Regulated Entity', 'Board']);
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
  expect(definitionHeading({ term: 'X', address: '2.1', text: '' })).toBe("RBI's definition, para 2.1");
  expect(definitionHeading(NBFC)).toBe("RBI's definition");
  expect(definitionText({ term: 'X', text: 'a'.repeat(300) })).toBe(`${'a'.repeat(300)}…`);
  expect(definitionText(BOARD)).toBe(BOARD.text);
});

it('reads the terms endpoint as a list or as { terms }, and anything else as none', () => {
  expect(termsOf([BOARD])).toEqual([BOARD]);
  expect(termsOf({ terms: [RE, { term: 1 }] })).toEqual([RE]);
  expect(termsOf(undefined)).toEqual([]);
  expect(termsOf({ error: 'x' })).toEqual([]);
});
