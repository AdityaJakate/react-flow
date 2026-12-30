import { expect, it } from 'vitest';
import type { AmendmentItem } from '../../api/admin';
import { canMarkManual, canRetry, filterOptions, groupByAmendment, itemWords, operationWords, statusLook } from './amendments';

it('says each operation in plain words, as the server does', () => {
  expect(operationWords({ kind: 'substitute_words', target: '5.2', oldWords: 'fifteen days', newWords: 'seven days' }))
    .toBe("In para 5.2, replace 'fifteen days' with 'seven days'.");
  expect(operationWords({ kind: 'delete_words', target: '5.2', part: 'clause (b)', oldWords: 'or a director' })).toBe("In para 5.2, clause (b): delete 'or a director'.");
  expect(operationWords({ kind: 'insert_words', target: '3', oldWords: 'bank', newWords: 'or NBFC', before: false })).toBe("In para 3, insert 'or NBFC' after 'bank'.");
  expect(operationWords({ kind: 'substitute_part', target: '7' })).toBe('Replace para 7 with new text.');
  expect(operationWords({ kind: 'substitute_part', target: '7', part: 'proviso' })).toBe('Replace the proviso of para 7 with new text.');
  expect(operationWords({ kind: 'insert_paragraph', target: '8', newNo: '8A' })).toBe('Insert para 8A after para 8.');
  expect(operationWords({ kind: 'insert_part', target: '6' })).toBe('In para 6: insert new text at its end.');
  expect(operationWords({ kind: 'delete_part', target: '9' })).toBe('Delete para 9.');
  expect(operationWords({ kind: 'delete_part', target: '6', part: 'proviso' })).toBe('In para 6: delete the proviso.');
  expect(operationWords({ kind: 'unread', sentence: 'Para 4 stands amended.' })).toBe("Couldn't read: Para 4 stands amended.");
  expect(operationWords(undefined)).toBe('The operation was not sent.');
});

const item = (i: Partial<AmendmentItem>): AmendmentItem => ({ id: 1, amendmentCode: 'nt-1', parentCode: 'md-1', status: 'applied', ...i });

it("prefers the server's words", () => {
  expect(itemWords(item({ words: 'Delete para 9.', operation: { kind: 'delete_part', target: '10' } }))).toBe('Delete para 9.');
  expect(itemWords(item({ operation: { kind: 'delete_part', target: '10' } }))).toBe('Delete para 10.');
});

it('groups operations by amendment in the order sent', () => {
  const groups = groupByAmendment([item({ id: 1, amendmentCode: 'nt-2' }), item({ id: 2, amendmentCode: 'nt-1' }), item({ id: 3, amendmentCode: 'nt-2' })]);
  expect(groups.map((g) => [g.code, g.items.map((i) => i.id)])).toEqual([['nt-2', [1, 3]], ['nt-1', [2]]]);
});

it('lets only failed and pending operations be retried or marked by hand', () => {
  expect(canMarkManual({ status: 'failed' })).toBe(true);
  expect(canMarkManual({ status: 'pending' })).toBe(true);
  expect(canMarkManual({ status: 'applied' })).toBe(false);
  expect(canRetry([{ status: 'applied' }, { status: 'manual' }])).toBe(false);
  expect(canRetry([{ status: 'applied' }, { status: 'failed' }])).toBe(true);
});

it('counts each filter and names each status', () => {
  expect(filterOptions({ applied: 10, failed: 2, pending: 1, manual: 0 }).map((o) => o.label))
    .toEqual(['Failed (2)', 'Pending (1)', 'Applied (10)', 'By hand (0)', 'All (13)']);
  expect(filterOptions(undefined).map((o) => o.label)).toEqual(['Failed', 'Pending', 'Applied', 'By hand', 'All']);
  expect(statusLook('manual')).toEqual({ label: 'Applied by hand', tone: 'neutral' });
  expect(statusLook('odd').label).toBe('odd');
});
