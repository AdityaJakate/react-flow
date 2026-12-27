import { expect, it } from 'vitest';
import type { ReviewCoverage } from '../../api/types';
import { checkedText, coverageLine, percentText, targetText } from './coverage';

const row = (r: Partial<ReviewCoverage> = {}): ReviewCoverage =>
  ({ entityType: 'NBFC', name: 'NBFC', liveDuties: 1071, reviewed: 128, percent: 12, ...r });

it('writes whole percentages without a decimal', () => {
  expect(percentText(12)).toBe('12%');
  expect(percentText(1.7)).toBe('1.7%');
});

it('says how much is checked and the target, or that none is set', () => {
  expect(coverageLine(row({ targetPercent: 50, targetBy: '2027-03-31' }))).toBe('12% of NBFC duties checked by an editor; target 50% by 31 Mar 2027.');
  expect(coverageLine(row())).toBe('12% of NBFC duties checked by an editor. No target set yet.');
  expect(coverageLine(row({ liveDuties: 0 }))).toBeUndefined();
});

it('writes the checked count with its share', () => {
  expect(checkedText(row({ reviewed: 1214 }))).toBe('1,214 (12%)');
  expect(targetText(row({ targetPercent: 50 }))).toBe('50%');
  expect(targetText(row())).toBeUndefined();
});
