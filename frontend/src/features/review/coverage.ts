import { fmtDate } from '../../api/format';
import type { ReviewCoverage } from '../../api/types';

/** 12 → "12%", 1.7 → "1.7%". */
export const percentText = (n: number) => `${Number.isInteger(n) ? n : n.toFixed(1)}%`;

/** "50% by 31 Mar 2027", "50%", or undefined when no target is set. */
export function targetText(row: Pick<ReviewCoverage, 'targetPercent' | 'targetBy'>): string | undefined {
  if (row.targetPercent == null) return undefined;
  return `${percentText(row.targetPercent)}${row.targetBy ? ` by ${fmtDate(row.targetBy)}` : ''}`;
}

/** "12% of NBFC duties checked by an editor; target 50% by 31 Mar 2027." Nothing for a type with no live duties. */
export function coverageLine(row: ReviewCoverage): string | undefined {
  if (!row.liveDuties) return undefined;
  const base = `${percentText(row.percent)} of ${row.entityType} duties checked by an editor`;
  const target = targetText(row);
  return target ? `${base}; target ${target}.` : `${base}. No target set yet.`;
}

/** "214 (12%)". */
export const checkedText = (row: Pick<ReviewCoverage, 'reviewed' | 'percent'>) =>
  `${row.reviewed.toLocaleString('en-IN')} (${percentText(row.percent)})`;
