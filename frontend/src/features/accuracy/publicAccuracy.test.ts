import { expect, it } from 'vitest';
import { HEADLINES, checkSentence, completeOnlyText, linesText, measuredOnText, publicChecks, reportsLine } from './publicAccuracy';

it('words each weekly email check for readers', () => {
  expect(checkSentence({ key: 'liveFromNotLiveDocuments', label: 'x', value: 0, met: true })).toBe('0 duties from documents that no longer apply');
  expect(checkSentence({ key: 'quotesShownNotVerified', label: 'x', value: 1, met: false })).toBe("1 quote shown that aren't RBI's exact sentence");
  expect(checkSentence({ key: 'ambiguousCitations', label: 'x', value: 12, met: false })).toBe('12 citations match more than one paragraph');
  expect(checkSentence({ key: 'documentsIncomplete', label: 'x', value: '72 (127 sentences)', met: false })).toBe('72 documents marked extraction incomplete');
  expect(checkSentence({ key: 'undated', label: 'x', value: '55.7%', target: 'under 5%', met: false })).toBe('55.7% of duties undated · target under 5%');
  expect(checkSentence({ key: 'new_check', label: 'Something new', value: 3, target: '0', met: false })).toBe('Something new: 3 · target 0');
});

it('works the checks out from the trust numbers, as the server sends no list of checks', () => {
  const checks = publicChecks({ gate: { met: false, reasons: ['x'], line: 'x' }, metrics: { liveFromNotLiveDocuments: 0, ambiguousCitations: 4 } });
  expect(checks.map((c) => [c.key, c.met])).toEqual([['liveFromNotLiveDocuments', true], ['ambiguousCitations', false]]);
  expect(publicChecks({ gate: { met: true, reasons: [], line: '' } })).toEqual([]);
  expect(publicChecks(undefined)).toEqual([]);
});

it('names the paragraph-level citation score for what it measures', () => {
  expect(HEADLINES.find((h) => h.key === 'citationAccuracy')?.label).toBe('Citations to the right paragraph');
});

it('says the reports of the month in one line, the most common kind last', () => {
  expect(reportsLine({ received: 12, beingChecked: 3, fixed: 5, noChange: 2, topType: 'date_or_deadline' }))
    .toBe('12 received · 3 being checked · 5 fixed · 2 no change, with the reason · most common: The date or deadline');
  expect(reportsLine({ received: 0, fixed: 0, noChange: 0, topType: null })).toBe('0 received · 0 fixed · 0 no change, with the reason');
  expect(reportsLine({ received: 2, topTypeLabel: 'Who it covers' })).toBe('2 received · 0 fixed · 0 no change, with the reason · most common: Who it covers');
  expect(reportsLine(undefined)).toBeUndefined();
});

it('reads the measured-on date from a day or an instant, and the other small parts', () => {
  expect(measuredOnText({ measuredOn: '2026-12-28' })).toBe('28 Dec 2026');
  expect(measuredOnText({ latest: { ranAt: '2026-12-27T05:00:00Z' } })).toBe('27 Dec 2026');
  expect(measuredOnText({})).toBeUndefined();
  expect(completeOnlyText({ recall: 94 }, 'recall')).toBe('Documents read in full: 94%');
  expect(completeOnlyText({ recall: null }, 'recall')).toBeUndefined();
  expect(linesText(1204)).toBe('1,204');
  expect(linesText(undefined)).toBe('Not counted');
});
