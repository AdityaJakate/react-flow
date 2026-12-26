import { obligation } from '../../test/fixtures';
import type { ImpactObligation } from '../../api/types';
import { aiCheckedLine, answersText, isNoteType, missingTextLine, paragraphsText, referenceLine, withAttribution } from './impact';

const io = (kind: 'RBI_TEXT' | 'AI_UNCHECKED' | 'REVIEWED', source = kind === 'RBI_TEXT' ? undefined : 'ai'): ImpactObligation =>
  ({ obligation: obligation({ sourceTag: { kind }, source }), changedAt: '2026-12-22T00:00:00Z' });

it('words the reference and date', () => {
  expect(referenceLine({ refNo: 'RBI/2026-27/330', issuedOn: '2026-12-22' })).toBe('RBI/2026-27/330, issued 22 Dec 2026');
  expect(referenceLine({ issuedOn: '2026-12-22' })).toBe('Issued 22 Dec 2026');
});

it('words the amended paragraphs', () => {
  expect(paragraphsText([])).toBe('');
  expect(paragraphsText(['7A'])).toBe('paragraph 7A');
  expect(paragraphsText(['6, 33, 45 to 49'])).toBe('paragraphs 6, 33, 45 to 49');
  expect(paragraphsText(['3', '5', '7(2)'])).toBe('paragraphs 3, 5, 7(2)');
});

it('words the answers behind the match', () => {
  expect(answersText([])).toBe('');
  expect(answersText([{ attr: 'entityType', question: 'Entity type', answer: 'NBFC' }, { attr: 'layer', question: 'Layer' }]))
    .toBe('Based on your answers: NBFC, Layer not answered.');
});

it('counts how many AI duties a person has checked', () => {
  expect(aiCheckedLine([io('RBI_TEXT')])).toBe('');
  expect(aiCheckedLine([io('AI_UNCHECKED'), io('REVIEWED')])).toBe('AI wrote these. 1 of 2 checked by an editor so far.');
  expect(aiCheckedLine([io('AI_UNCHECKED'), io('RBI_TEXT')])).toBe('AI wrote 1 of these. 0 of 1 checked by an editor so far.');
  // An editor's own duty is tagged REVIEWED too, but AI didn't write it.
  expect(aiCheckedLine([io('REVIEWED', 'editor')])).toBe('');
  const editorWritten: ImpactObligation = { obligation: obligation({ sourceTag: { kind: 'REVIEWED' } }), changedAt: '2026-12-22T00:00:00Z' };
  expect(aiCheckedLine([io('AI_UNCHECKED'), editorWritten])).toBe('AI wrote 1 of these. 0 of 1 checked by an editor so far.');
});

it('marks rows that may come from another amendment, and says where missing text is', () => {
  expect(withAttribution({ para: '3', kind: 'Rewritten', attributed: true, note: 'n' }).note).toBe('n');
  expect(withAttribution({ para: '3', kind: 'Rewritten', attributed: false }).note).toBe('May come from another amendment.');
  expect(missingTextLine({ para: '19' })).toBe("Not stored here. Read paragraph 19 on RBI's page.");
  expect([isNoteType('Notification'), isNoteType('Amendment'), isNoteType('Master Direction')]).toEqual([true, true, false]);
});
