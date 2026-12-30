import type { AuditItem, DutyTypeStats, ReviewStats } from '../../api/admin';
import { dutyTypeLabel } from '../../components/DutyBadges';

/** "8.3%", or "None audited" when the rate is null. */
export const rateText = (rate: number | null | undefined) => (rate == null ? 'None audited' : `${rate.toLocaleString('en-IN', { maximumFractionDigits: 1 })}%`);

/** "Unsorted" for duties with no type yet, else the type's label. */
export const typeName = (t: DutyTypeStats['dutyType']) => (t === 'unsorted' ? 'Unsorted' : dutyTypeLabel(t));

/** "Full second checks" or "Sample (25%)": what a high-risk accept of this type needs now. */
export function modeText(t: Pick<DutyTypeStats, 'mode'>, rules?: ReviewStats['rules']): string {
  if (t.mode === 'full') return 'Full second checks';
  return rules ? `Sample (${rules.highRiskAuditPercent}% audited)` : 'Sample';
}

/** The rules as one sentence, from the server's own numbers. */
export function rulesLine(r: ReviewStats['rules']): string {
  return `A blind audit takes ${r.auditPercent}% of accepted lines (${r.highRiskAuditPercent}% of high-risk, ${r.batchAuditPercent}% of batch-accepted). `
    + `A duty type moves from full second checks to a sample once ${r.sampleAfterAudited} of its lines are audited with ${r.maxErrorRatePercent}% errors or fewer, `
    + `and goes back to full checks when its 30-day error rate is over ${r.maxErrorRatePercent}%. Batch accept turns off above ${r.batchMaxErrorRatePercent}%.`;
}

const SAMPLE_TEXT: Record<string, string> = { accepted: 'Accepted line', high_risk: 'High-risk line', batch: 'Batch-accepted line' };
/** Why the line is in the audit: one of the sampled kinds. */
export const sampleText = (kind: AuditItem['sampleKind']) => SAMPLE_TEXT[kind] ?? 'Sampled line';

/** With one editor, nothing can be second-checked or audited; the server says so, or we do. */
export function oneEditorNote(editors: number | undefined, note: string | null | undefined): string | undefined {
  if (note) return note;
  if (editors === 1) return 'Only one editor account exists, so high-risk lines stay pending until a second editor signs in.';
  return undefined;
}
