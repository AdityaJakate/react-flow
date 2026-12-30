import { expect, it } from 'vitest';
import { AI_LABELLED_LINE, MEASURES, gateCheckState, gateChecks, labelledByAi, percentText, targetState } from './accuracy';

it('lists the measures with the phase 1 targets, clause accuracy (phase 3) beside citation accuracy and with no target', () => {
  expect(MEASURES.map((m) => [m.label, m.target])).toEqual([
    ['Recall', 90], ['Precision', 95], ['Citation accuracy', 98], ['Clause accuracy', undefined], ['Exact span', undefined], ['Meaning kept', undefined], ['Due agreement', undefined],
  ]);
});

it('words a score, and a score with nothing to count', () => {
  expect(percentText(87.46)).toBe('87.5%');
  expect(percentText(90)).toBe('90%');
  expect(percentText(null)).toBe('Not measured');
  expect(percentText()).toBe('Not measured');
});

it('says whether a score meets its target', () => {
  expect(targetState(91, 90)).toBe('met');
  expect(targetState(90, 90)).toBe('met');
  expect(targetState(89.9, 90)).toBe('below');
  expect(targetState(50)).toBe('none');
  expect(targetState(null, 90)).toBe('none');
});

it('knows when an AI labelled the hand-checked set', () => {
  expect(AI_LABELLED_LINE).toBe('The hand-checked set was labelled by an AI compliance agent, not a person.');
  expect(labelledByAi({ labelledByAi: true })).toBe(true);
  expect(labelledByAi({ latest: { ranAt: 'x', overall: {}, documents: [], labelledBy: ['Compliance expert agent (AI), not a person'] } })).toBe(true);
  expect(labelledByAi({ latest: { ranAt: 'x', overall: {}, documents: [], labelledBy: ['Asha, compliance officer'] } })).toBe(false);
  expect(labelledByAi({})).toBe(false);
});

it("uses the server's own gate checks when it lists them", () => {
  const checks = [{ key: 'ambiguousCitations', label: 'Ambiguous citations', value: 2, target: '0', met: false }];
  expect(gateChecks({ gate: { met: false, reasons: [], line: 'x', checks } })).toBe(checks);
});

it('works the gate checks out from the trust numbers, the new ones included', () => {
  const checks = gateChecks({ metrics: {
    liveFromNotLiveDocuments: 0, quotesShownNotVerified: 3, quotesNotInText: ['a', 'b'], undatedPercent: 55.7, undatedTargetPercent: 5,
    ambiguousCitations: 0, hiddenQuotesAwaitingReanchor: 4, documentsCapHit: 1,
  } });
  expect(checks.map((c) => [c.label, c.value, c.target, gateCheckState(c)])).toEqual([
    ['Duties of documents that no longer apply', 0, '0', 'Met'],
    ["Quotes shown that aren't checked against RBI's text", 3, '0', 'Not met'],
    ["Stored quotes not found in RBI's text", 2, '0', 'Not met'],
    ['Duties with no due date', '55.7%', 'under 5%', 'Not met'],
    ['Citations that fit more than one paragraph', 0, '0', 'Met'],
    ['Quotes hidden until they are re-anchored', 4, '0', 'Not met'],
    ['Documents with exactly 25 AI duties: extraction may be incomplete', 1, '0', 'Reported only'],
  ]);
  expect(gateChecks({ metrics: { ambiguousCitations: 1 } }).map((c) => c.key)).toEqual(['ambiguousCitations']);
  expect(gateChecks({})).toEqual([]);
});

it('gates on the cap hit and on incomplete documents once the server reads by chapter, naming the documents', () => {
  const checks = gateChecks({ metrics: {
    documentsCapHit: 2, documentsCapHitCodes: ['md-1', 'md-2'], documentsIncomplete: 72, documentsIncompleteCodes: ['gov'], openDutySentences: 127,
  } });
  expect(checks.map((c) => [c.label, c.value, gateCheckState(c), c.codes])).toEqual([
    ["Documents whose AI reading hit the 25-duty limit in a chapter", 2, 'Not met', ['md-1', 'md-2']],
    ['Documents marked extraction incomplete (duty sentences with no duty or reason)', '72 (127 sentences)', 'Not met', ['gov']],
  ]);
  expect(gateChecks({ metrics: { documentsCapHit: 0, documentsIncomplete: 0, openDutySentences: 0 } }).map(gateCheckState)).toEqual(['Met', 'Met']);
});
