import { expect, it } from 'vitest';
import { modeText, oneEditorNote, rateText, rulesLine, sampleText, typeName } from './stats';

const rules = { auditPercent: 10, highRiskAuditPercent: 25, batchAuditPercent: 20, sampleAfterAudited: 100, maxErrorRatePercent: 2, batchMaxErrorRatePercent: 3 };

it('words rates, types, modes and sample kinds', () => {
  expect(rateText(8.3)).toBe('8.3%');
  expect(rateText(0)).toBe('0%');
  expect(rateText(null)).toBe('None audited');
  expect(typeName('unsorted')).toBe('Unsorted');
  expect(typeName('board_approval')).toBe('Board approval');
  expect(modeText({ mode: 'full' }, rules)).toBe('Full second checks');
  expect(modeText({ mode: 'sample' }, rules)).toBe('Sample (25% audited)');
  expect(sampleText('batch')).toBe('Batch-accepted line');
  expect(sampleText('other')).toBe('Sampled line');
});

it("states the rules from the server's numbers", () => {
  expect(rulesLine(rules)).toBe('A blind audit takes 10% of accepted lines (25% of high-risk, 20% of batch-accepted). '
    + 'A duty type moves from full second checks to a sample once 100 of its lines are audited with 2% errors or fewer, '
    + 'and goes back to full checks when its 30-day error rate is over 2%. Batch accept turns off above 3%.');
});

it("says so when there's only one editor, preferring the server's own words", () => {
  expect(oneEditorNote(1, undefined)).toMatch(/Only one editor account exists/);
  expect(oneEditorNote(1, 'Server note.')).toBe('Server note.');
  expect(oneEditorNote(2, null)).toBeUndefined();
});
