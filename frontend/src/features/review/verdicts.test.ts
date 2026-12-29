import { expect, it } from 'vitest';
import { reviewItem } from '../../test/reviewFixtures';
import {
  DEFAULT_REASONS, changeLines, changesOf, draftOf, hasChanges, historyLine, lockedText, needsReason, pendingText, progressText, reasonErrors,
  MERGE_NOTE, riskChips, secondCheckCause, secondCheckNote,
} from './verdicts';

const item = reviewItem({ title: 'Report frauds within 14 days', plain: 'Tell RBI within 14 days.', dueText: 'within 14 days', para: '2', address: 'Ch IV, 2(1)(b)',
  dutyType: 'return', functions: ['cco'] });

it('needs a reason for edit, split, merge, reject and a failed check, and a note for Other', () => {
  expect(['edit', 'split', 'merge', 'reject', 'second_check_fail', 'audit_fail'].every((v) => needsReason(v as never))).toBe(true);
  expect(needsReason('accept')).toBe(false);
  expect(reasonErrors('reject', undefined, '', DEFAULT_REASONS).reason).toMatch(/Pick a reason first/);
  expect(reasonErrors('accept', undefined, '', DEFAULT_REASONS)).toEqual({});
  expect(reasonErrors('edit', 'other', '  ', DEFAULT_REASONS).note).toBe('Say why in the note: the reason is Other.');
  expect(reasonErrors('edit', 'other', 'RBI says 21.', DEFAULT_REASONS)).toEqual({});
  expect(reasonErrors('accept', undefined, 'x'.repeat(1001), DEFAULT_REASONS).note).toMatch(/1,000/);
});

it('sends only the fields that changed, with who whenever the type or who changes', () => {
  const d = draftOf(item);
  expect(hasChanges(changesOf(item, d))).toBe(false);
  expect(changesOf(item, { ...d, title: ' Report frauds within 21 days ' })).toEqual({ title: 'Report frauds within 21 days' });
  expect(changesOf(item, { ...d, functions: ['cco', 'board'] })).toEqual({ functions: ['cco', 'board'] });
  expect(changesOf(item, { ...d, functions: ['cco'] })).toEqual({});
  expect(changesOf(item, { ...d, dutyType: 'process' })).toEqual({ dutyType: 'process', functions: ['cco'] });
  // Who must do it goes only to a server that sends it.
  expect(changesOf(item, { ...d, bearer: 'rbi' })).toEqual({});
  const withBearer = { ...item, bearer: 'entity' as const };
  expect(changesOf(withBearer, { ...draftOf(withBearer), bearer: 'rbi' })).toEqual({ bearer: 'rbi' });
});

it('says when an edit will wait for a second editor: the citation, a number or date, or a meaning word', () => {
  expect(secondCheckCause(item, { para: '3' })).toBe('citation');
  expect(secondCheckCause(item, { dueText: 'within 21 days' })).toBe('figure');
  expect(secondCheckCause(item, { plain: 'Tell RBI within 14 days if it may.' })).toBe('meaning');
  expect(secondCheckCause(item, { plain: 'Inform RBI within 14 days.' })).toBeUndefined();
  // A month next to a number is a date; "may" alone is a meaning word.
  expect(secondCheckCause({ ...item, dueText: 'by 31 May 2027' }, { dueText: 'by 31 June 2027' })).toBe('figure');
  expect(secondCheckCause({ ...item, dueText: 'by May 31' }, { dueText: 'by Jun 31' })).toBe('figure');
  expect(secondCheckNote(item, { dueText: 'within 21 days' }))
    .toBe('Your edit changes a number or date, so a second editor checks it. Until then it shows "Edited, second check pending" and stays out of calendar exports.');
  expect(secondCheckNote(item, {})).toBeUndefined();
  expect(secondCheckNote({ ...item, highRisk: true }, {})).toMatch(/high-risk line/);
});

it('says a merge waits for a second editor when it merges a high-risk duty away, and that a failed check brings the duties back', () => {
  expect(MERGE_NOTE).toBe('Merging a high-risk duty waits for a second editor. If that check fails, the merge is undone and the merged duties come back to check.');
  expect(secondCheckNote(item, {}, [{ highRisk: false }, { highRisk: true }])).toBe(MERGE_NOTE);
  expect(secondCheckNote(item, {}, [{ highRisk: false }])).toBeUndefined();
  expect(secondCheckNote(item, {}, [])).toBeUndefined();
  // With an edit that waits too, both are said.
  expect(secondCheckNote(item, { dueText: 'within 21 days' }, [{ highRisk: true }])).toBe(`${MERGE_NOTE} Your edit changes a number or date, so a second editor checks it.`);
  // This duty high-risk, the picked ones not: it may wait, and a failed check brings them back.
  expect(secondCheckNote({ ...item, highRisk: true }, {}, [{ highRisk: false }])).toMatch(/may need to check the merge after you\. If that check fails, the merged duties come back\./);
});

it("chips the server's risk reasons and the checks, without saying a failure twice", () => {
  expect(riskChips({ riskReasons: [{ code: 'dated_due', label: 'Has a date' }, { code: 'return', label: 'Return to RBI' }],
    checks: { sentenceFound: true, factsMatch: false, meaningKept: true, dueRead: true } }))
    .toEqual([{ key: 'dated_due', text: 'Has a date', tone: 'amber' }, { key: 'return', text: 'Return to RBI', tone: 'purple' },
      { key: 'checks', text: '1 check failed', tone: 'red' }]);
  expect(riskChips({ riskReasons: [{ code: 'failed_check', label: 'An automatic check failed' }], checks: { sentenceFound: false, factsMatch: false } })
    .map((c) => c.text)).toEqual(['An automatic check failed']);
  expect(riskChips({ checks: { sentenceFound: true, factsMatch: true, meaningKept: true, dueRead: true } }).map((c) => c.text)).toEqual(['All checks passed']);
  // A check that couldn't run says nothing here.
  expect(riskChips({ checks: { factsMatch: true } })).toEqual([]);
  expect(riskChips({})).toEqual([]);
});

it('words progress, history rows, changes, locks and a pending second check', () => {
  expect(progressText({ document: 'md-12', total: 31, left: 9, done: 22 })).toBe('9 of 31 left');
  expect(progressText({ document: 'md-12', total: 31, left: 0, done: 31 })).toBe('All 31 checked');
  expect(historyLine({ id: 1, verdict: 'edit', actor: 'asha', at: '2026-12-28T06:00:00Z' })).toBe('Edited by asha · 28 Dec 2026');
  expect(changeLines({ due: { before: 'within 14 days', after: 'within 21 days' }, dutyType: { before: 'process', after: 'return' }, functions: { before: [], after: ['cco'] } }))
    .toEqual(['By when: within 14 days → within 21 days', 'Duty type: Process → Return', 'Who: none → cco']);
  expect(lockedText(['title', 'due'])).toBe('Locked from AI re-reads: Must do, By when.');
  expect(lockedText([])).toBeUndefined();
  expect(pendingText({ state: 'pending', reason: 'edit', by: 'asha', at: '2026-12-28T06:00:00Z' })).toBe('Edited by asha on 28 Dec 2026, second check pending.');
  expect(pendingText({ state: 'pending', reason: 'high_risk_accept' })).toBe('Accepted (high-risk), second check pending.');
});
