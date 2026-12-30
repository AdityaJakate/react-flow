import { expect, it } from 'vitest';
import type { DutySentence } from '../../api/admin';
import { reviewItem } from '../../test/reviewFixtures';
import { completeness, dutyWordPieces, labelCounts, missedOf, othersOf, sentencesOf } from './completeness';

const s = (id: number, patch: Partial<DutySentence> = {}): DutySentence => ({ id, sentence: `Sentence ${id} shall apply.`, disposition: 'open', ...patch });

it("counts open sentences of the entity's as missed, and leaves out others' duties", () => {
  const all = [s(1), s(2, { bearer: 'rbi' }), s(3, { disposition: 'no_duty' }), s(4, { bearer: 'entity' })];
  expect(missedOf(all).map((x) => x.id)).toEqual([1, 4]);
  expect(othersOf(all).map((x) => x.id)).toEqual([2]);
  expect(sentencesOf([s(1)])).toHaveLength(1);
  expect(sentencesOf({ items: [s(1), s(2)] })).toHaveLength(2);
  expect(sentencesOf(undefined)).toEqual([]);
});

it('says the extraction is incomplete with the counts when sent, or the number missed', () => {
  expect(completeness({ items: [s(1)], matched: 31, total: 40 })).toEqual({ complete: false, title: 'Extraction incomplete: 31 of 40 duty sentences matched',
    line: 'This document stays out of the weekly email until every flagged sentence has a duty or a reason.' });
  expect(completeness([s(1), s(2)]).title).toBe('Extraction incomplete: 2 duty sentences have no duty yet');
  expect(completeness([s(1)]).title).toBe('Extraction incomplete: 1 duty sentence has no duty yet');
  expect(completeness({ items: [s(1, { disposition: 'added' })], matched: 40, total: 40 })).toMatchObject({ complete: true });
  expect(completeness({ items: [s(2, { bearer: 'rbi' })] }).title).toBe('Extraction complete');
});

it('marks the duty words in a sentence', () => {
  expect(dutyWordPieces('The Board shall not lend and banks are required to report.')).toEqual([
    { text: 'The Board ', duty: false }, { text: 'shall not', duty: true }, { text: ' lend and banks ', duty: false },
    { text: 'are required to', duty: true }, { text: ' report.', duty: false },
  ]);
});

it('counts lines by label from progress, and AUTO_CHECKED from the lines listed', () => {
  const items = [reviewItem({ code: 'a', sourceTag: 'AUTO_CHECKED' }), reviewItem({ code: 'b' }),
    reviewItem({ code: 'c', reviewState: 'reviewed' }), reviewItem({ code: 'd', sourceTag: 'SECOND_CHECK_PENDING', reviewState: 'reviewed' })];
  expect(labelCounts(items)).toEqual({ checked: 1, secondCheck: 1, autoChecked: 1, aiDraft: 1, total: 4, partial: false });
  expect(labelCounts(items, { document: 'x', total: 31, left: 9, done: 22, pendingSecondCheck: 3 }))
    .toEqual({ checked: 19, secondCheck: 3, autoChecked: 1, aiDraft: 8, total: 31, partial: true });
});
