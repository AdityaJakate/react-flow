import { expect, it } from 'vitest';
import { CANT_CHECK_TEXT, checkChips, meaningWordRanges, otherProblems, paragraphMatches, parseAddress, quoteRange, segments, storedQuoteRange } from './checks';

it('makes one chip per check, passed or failed, and leaves out checks not sent', () => {
  expect(checkChips()).toEqual([]);
  expect(checkChips({ sentenceFound: true, factsMatch: true, meaningKept: true, dueRead: true }).map((c) => c.text))
    .toEqual(['Exact sentence found', 'Numbers and dates match', 'Meaning words kept', 'Due rule read']);
  expect(checkChips({ sentenceFound: false, dueRead: false }).map((c) => [c.state, c.text]))
    .toEqual([['fail', 'Exact sentence not found'], ['fail', 'Due rule not read']]);
});

it('names mismatched numbers and dropped meaning words on the failed chips', () => {
  const chips = checkChips({ factsMatch: false, meaningKept: false, mismatchedFacts: ['21 days', '₹1 crore'], meaningWordsDropped: ['provided that'] });
  expect(chips.map((c) => c.text)).toEqual(["Numbers and dates don't match: 21 days, ₹1 crore", 'Meaning word dropped: provided that']);
});

it("uses the server's own problem line for a failed chip when it gives no list", () => {
  const checks = { meaningKept: false, problems: ['Meaning word dropped: provided that', 'Quote is the whole paragraph'] };
  expect(checkChips(checks).map((c) => c.text)).toEqual(['Meaning word dropped: provided that']);
  expect(otherProblems(checks)).toEqual(['Quote is the whole paragraph']);
});

it("reads the server's problem lines: figures not in RBI's text, a flipped meaning word, no stored text", () => {
  const checks = { sentenceFound: true, factsMatch: false, meaningKept: false, dueRead: true,
    problems: ["Not in RBI's text: 21 days, ₹1 crore", 'Meaning flipped: shall became may', 'Meaning word dropped: provided that'] };
  expect(checkChips(checks).map((c) => c.text)).toEqual([
    'Exact sentence found', "Numbers and dates don't match: 21 days, ₹1 crore", 'Meaning flipped: shall became may', 'Due rule read',
  ]);
  // The second meaning problem isn't on a chip, so it is listed.
  expect(otherProblems(checks)).toEqual(['Meaning word dropped: provided that']);
  const none = { sentenceFound: null, factsMatch: null, meaningKept: null, dueRead: null, problems: ["Can't check: RBI's text isn't stored."] };
  expect(otherProblems(none)).toEqual([]);
});

it("says once that the checks can't run when RBI's text isn't stored, naming them when only some couldn't", () => {
  expect(checkChips({ sentenceFound: null, factsMatch: null, meaningKept: null, dueRead: null }))
    .toEqual([{ key: 'unknown', state: 'unknown', text: CANT_CHECK_TEXT, detail: undefined }]);
  expect(CANT_CHECK_TEXT).toBe("Can't check: RBI's text isn't stored");
  const mixed = checkChips({ sentenceFound: null, factsMatch: null, meaningKept: true, dueRead: true });
  expect(mixed.map((c) => c.text)).toEqual(['Meaning words kept', 'Due rule read', CANT_CHECK_TEXT]);
  expect(mixed[2].detail).toBe('exact sentence, numbers and dates');
});

it('finds meaning words, the longer one first', () => {
  const text = 'An NBFC shall not lend, provided that it may lend not less than ₹1 lakh.';
  expect(meaningWordRanges(text).map(([a, b]) => text.slice(a, b))).toEqual(['shall not', 'provided that', 'may', 'not less than']);
  // Parts of other words are not meaning words.
  expect(meaningWordRanges('Mayor, onlyness, shallow')).toEqual([]);
});

it('reads clause addresses in the forms the server and the model use', () => {
  expect(parseAddress('IV/2')).toEqual({ chapter: 'iv', no: '2' });
  expect(parseAddress('Ch IV, 2')).toEqual({ chapter: 'iv', no: '2' });
  expect(parseAddress('IV-2')).toEqual({ chapter: 'iv', no: '2' });
  expect(parseAddress('Ch IV, 2(1)(b)')).toEqual({ chapter: 'iv', no: '2(1)(b)' });
  expect(parseAddress('Para 5.1')).toEqual({ no: '5.1' });
  expect(parseAddress('12A')).toEqual({ no: '12a' });
  expect(parseAddress('2')).toEqual({ no: '2' });
});

it('matches an address to the stored paragraph in the right chapter', () => {
  expect(paragraphMatches('IV/2', { no: '2', chapter: 'Chapter IV' })).toBe(true);
  expect(paragraphMatches('IV/2', { no: '2', chapter: 'Chapter I' })).toBe(false);
  expect(paragraphMatches('Ch IV, 2(1)(b)', { no: '2', chapter: 'Chapter IV' })).toBe(true);
  expect(paragraphMatches('Para 5.1', { no: '5.1' })).toBe(true);
  expect(paragraphMatches('5.1', { no: '5' })).toBe(false);
});

const para = { no: '2', chapter: 'Chapter IV', text: 'Scope. Every NBFC shall report frauds within 14 days. Provided that small ones may wait.' };

it("marks the quote at the server's offsets in the named paragraph", () => {
  const start = para.text.indexOf('Every');
  const end = para.text.indexOf('days.') + 5;
  expect(quoteRange({ quoteStart: start, quoteEnd: end, quotePara: 'IV/2' }, para, false)).toEqual([start, end]);
  // Not the named paragraph: nothing marked here.
  expect(quoteRange({ quoteStart: start, quoteEnd: end, quotePara: 'I/2' }, para, false)).toBeUndefined();
  // Offsets outside the text are not trusted.
  expect(quoteRange({ quoteStart: 5, quoteEnd: 500, quotePara: 'IV/2' }, para, false)).toBeUndefined();
});

it("falls back to finding the stored quote word for word when offsets don't give it", () => {
  const storedQuote = 'shall report frauds';
  const at = para.text.indexOf(storedQuote);
  expect(quoteRange({ storedQuote }, para, true)).toEqual([at, at + storedQuote.length]);
  expect(quoteRange({ storedQuote, quoteStart: 0, quoteEnd: 6, quotePara: 'IV/2' }, para, false)).toEqual([at, at + storedQuote.length]);
  expect(quoteRange({ storedQuote: 'not in the text' }, para, true)).toBeUndefined();
});

it('cuts a text into quoted and meaning-word runs that join back to the text', () => {
  const start = para.text.indexOf('Every');
  const end = para.text.indexOf('days.') + 5;
  const parts = segments(para.text, [start, end]);
  expect(parts.map((p) => p.text).join('')).toBe(para.text);
  expect(parts.filter((p) => p.quoted).map((p) => p.text).join('')).toBe('Every NBFC shall report frauds within 14 days.');
  expect(parts.filter((p) => p.meaning).map((p) => p.text)).toEqual(['shall', 'Provided that', 'may']);
  expect(parts.find((p) => p.text === 'shall')).toMatchObject({ quoted: true, meaning: true });
});

it('marks the sentence inside the stored quote only when the offsets count in the quote', () => {
  const storedQuote = 'Scope. Every NBFC shall report frauds.';
  expect(storedQuoteRange({ storedQuote, quoteStart: 7, quoteEnd: 38, quoteAnchor: 'stored_quote' })).toEqual([7, 38]);
  expect(storedQuoteRange({ storedQuote, quoteStart: 7, quoteEnd: 38 })).toBeUndefined();
  expect(storedQuoteRange({ storedQuote, quoteStart: 7, quoteEnd: 90, quoteAnchor: 'stored_quote' })).toBeUndefined();
});
