import type {
  AiCheck, DutyChanges, HistoryRow, LockedField, ReviewItem, ReviewProgress, ReviewReason, SecondCheck, Verdict,
} from '../../api/admin';
import { fmtInstant } from '../../api/format';
import type { Bearer, DutyFunction, DutyType } from '../../api/types';
import type { Tone } from '../../components/ui';
import { dutyTypeLabel } from '../../components/DutyBadges';
import { bearerText } from '../dutyCard/dutyCard';
import { meaningWordRanges } from './checks';

/** The reasons built in, as the server lists them, for a server that doesn't send its list. */
export const DEFAULT_REASONS: ReviewReason[] = [
  { code: 'condition_left_out', label: 'A condition was left out' },
  { code: 'wrong_date_or_number', label: 'Wrong date or number' },
  { code: 'wrong_paragraph', label: 'Wrong paragraph' },
  { code: 'not_entity_duty', label: "Not the entity's duty" },
  { code: 'withdrawn_rule', label: 'The rule is withdrawn' },
  { code: 'two_duties_in_one', label: 'Two duties in one' },
  { code: 'wording_unclear', label: 'Wording unclear' },
  { code: 'other', label: 'Other (note required)', needsNote: true },
];

/** The verdicts that need a reason. */
const WITH_REASON = new Set<string>(['edit', 'split', 'merge', 'reject', 'second_check_fail']);
export const needsReason = (v: Verdict | 'audit_fail') => v === 'audit_fail' || WITH_REASON.has(v);
export const needsNote = (reasonCode: string | undefined, reasons: ReviewReason[]) =>
  !!reasonCode && (reasons.find((r) => r.code === reasonCode)?.needsNote ?? reasonCode === 'other');

export const NOTE_MAX = 1000;

/** What is wrong with a verdict's reason and note before it is sent; empty when it can go. */
export function reasonErrors(v: Verdict | 'audit_fail', reasonCode: string | undefined, note: string, reasons: ReviewReason[]): { reason?: string; note?: string } {
  const errors: { reason?: string; note?: string } = {};
  if (needsReason(v) && !reasonCode) errors.reason = 'Pick a reason first: edit, split, merge and reject each need one.';
  if (needsNote(reasonCode, reasons) && !note.trim()) errors.note = 'Say why in the note: the reason is Other.';
  if (note.trim().length > NOTE_MAX) errors.note = 'Keep the note under 1,000 characters.';
  return errors;
}

/** The editable fields of the AI line, as the review screen holds them. */
export type Draft = {
  title: string; plain: string; dueText: string; para: string; address: string;
  dutyType: DutyType; functions: DutyFunction[]; bearer: Bearer;
};

export function draftOf(item: ReviewItem): Draft {
  return {
    title: item.title, plain: item.plain ?? '', dueText: item.dueText ?? '', para: item.para ?? '', address: item.address ?? '',
    dutyType: item.dutyType ?? 'process', functions: [...item.functions], bearer: item.bearer ?? 'entity',
  };
}

const sameList = (a: string[], b: string[]) => a.length === b.length && [...a].sort().join() === [...b].sort().join();

/**
 * The fields an edit changes, as the verdict sends them; empty when nothing differs. `bearer` only goes to a server
 * that sends one (C3), as older ones refuse keys they don't know.
 */
export function changesOf(item: ReviewItem, d: Draft): DutyChanges {
  const was = draftOf(item);
  const c: DutyChanges = {};
  if (d.title.trim() !== was.title) c.title = d.title.trim();
  if (d.plain.trim() !== was.plain) c.plain = d.plain.trim();
  if (d.dueText.trim() !== was.dueText) c.dueText = d.dueText.trim();
  if (d.para.trim() !== was.para) c.para = d.para.trim();
  if (d.address.trim() !== was.address) c.address = d.address.trim();
  const typeChanged = d.dutyType !== was.dutyType;
  const whoChanged = !sameList(d.functions, was.functions);
  if (typeChanged) c.dutyType = d.dutyType;
  // The server sets the type and who together; who alone keeps the type.
  if (typeChanged || whoChanged) c.functions = d.functions;
  if (item.bearer !== undefined && d.bearer !== was.bearer) c.bearer = d.bearer;
  return c;
}

export const hasChanges = (c: DutyChanges) => Object.keys(c).length > 0;

// Numbers, amounts and dates, as the server's fact check reads them: digits (with commas and points), and month names
// next to a number ("31 May", "May 2"), so the word "may" alone stays a meaning word.
const MONTHS = 'jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?';
const FIGURES = new RegExp(`\\d[\\d,.]*|\\b(?:${MONTHS})\\b(?=\\s+\\d)|(?<=\\d\\s+)(?:${MONTHS})\\b`, 'gi');
const figures = (s: string) => (s.match(FIGURES) ?? []).map((x) => x.toLowerCase().replace(/[,.]$/, '')).sort().join('|');
const meaningWords = (s: string) => meaningWordRanges(s).map(([a, b]) => s.slice(a, b).toLowerCase().replace(/\s+/g, ' ')).sort().join('|');

/**
 * What in an edit makes the server ask for a second editor, as far as this screen can tell: the citation, a number or
 * date, or a meaning word. The server decides; its message after saving says what it did.
 */
export function secondCheckCause(item: ReviewItem, c: DutyChanges): 'citation' | 'figure' | 'meaning' | undefined {
  if (c.para !== undefined || c.address !== undefined) return 'citation';
  const before = [item.title, item.plain ?? '', item.dueText ?? ''].join(' ');
  const after = [c.title ?? item.title, c.plain ?? item.plain ?? '', c.dueText ?? item.dueText ?? ''].join(' ');
  if (figures(before) !== figures(after)) return 'figure';
  if (meaningWords(before) !== meaningWords(after)) return 'meaning';
  return undefined;
}

const CAUSE_TEXT = { citation: 'the citation', figure: 'a number or date', meaning: 'a meaning word' } as const;
const PENDING_TAIL = 'Until then it shows "Edited, second check pending" and stays out of calendar exports.';

export const MERGE_NOTE = 'Merging a high-risk duty waits for a second editor. If that check fails, the merge is undone and the merged duties come back to check.';

/**
 * The note under the verdict buttons: why this edit (or this high-risk line) will wait for a second editor. `merging`:
 * the duties picked in the Merge form, while it is open; merging a high-risk one away waits for a second editor, as the
 * server's rule says.
 */
export function secondCheckNote(item: ReviewItem, c: DutyChanges, merging?: Pick<ReviewItem, 'highRisk'>[]): string | undefined {
  const cause = hasChanges(c) ? secondCheckCause(item, c) : undefined;
  const edit = cause ? `Your edit changes ${CAUSE_TEXT[cause]}, so a second editor checks it.` : undefined;
  if (merging?.some((m) => m.highRisk)) return edit ? `${MERGE_NOTE} ${edit}` : MERGE_NOTE;
  if (edit) return `${edit} ${PENDING_TAIL}`;
  if (item.highRisk) {
    return merging ? 'This is a high-risk line, so a second editor may need to check the merge after you. If that check fails, the merged duties come back.'
      : 'This is a high-risk line, so a second editor may need to check it after you. The message after you decide says which.';
  }
  return undefined;
}

export const RECORD_LINE = 'Every action is kept with who, when and what you saw. Taking a review back adds a new entry; it never erases one.';

const VERDICT_TEXT: Record<string, string> = {
  accept: 'Accepted', edit: 'Edited', reject: 'Rejected', split: 'Split', merge: 'Merged', add: 'Added',
  take_back: 'Taken back', second_check_pass: 'Second check passed', second_check_fail: 'Second check failed',
  // Phase 3: RBI's text changed under a checked duty, so it went back to check.
  reopen: 'Back to check', carve_out_confirm: 'Carve-out confirmed', carve_out_reject: 'Carve-out set aside',
};
export const verdictText = (v: string) => VERDICT_TEXT[v] ?? v;

const FIELD_TEXT: Record<string, string> = {
  title: 'Must do', plain: 'Plain line', due: 'By when', dueText: 'By when', para: 'Citation', address: 'Clause',
  dutyType: 'Duty type', functions: 'Who', bearer: 'Who must do it',
};
export const fieldText = (k: string) => FIELD_TEXT[k] ?? k;

const valueText = (k: string, v: unknown): string => {
  if (v == null || v === '') return 'empty';
  if (Array.isArray(v)) return v.length ? v.join(', ') : 'none';
  if (k === 'dutyType') return dutyTypeLabel(String(v));
  if (k === 'bearer') return bearerText(String(v));
  return String(v);
};

/** "By when: within 14 days → within 21 days", one per changed field. */
export function changeLines(changes?: HistoryRow['changes']): string[] {
  if (!changes) return [];
  return Object.entries(changes).map(([k, { before, after }]) => `${fieldText(k)}: ${valueText(k, before)} → ${valueText(k, after)}`);
}

/** "Edited by asha · 28 Dec 2026", leaving out what isn't known. */
export function historyLine(r: HistoryRow): string {
  return [verdictText(r.verdict), r.actor && `by ${r.actor}`].filter(Boolean).join(' ') + (r.at ? ` · ${fmtInstant(r.at)}` : '');
}

export const lockedText = (fields?: LockedField[]) =>
  (fields?.length ? `Locked from AI re-reads: ${fields.map(fieldText).join(', ')}.` : undefined);

const PENDING_WHY: Record<string, string> = {
  edit: 'Edited', reject: 'Rejected', high_risk_accept: 'Accepted (high-risk)', high_risk_edit: 'Edited (high-risk)', high_risk_add: 'Added (high-risk)',
};

/** "Edited by asha on 28 Dec 2026, second check pending." */
export function pendingText(s: SecondCheck): string {
  const what = PENDING_WHY[s.reason ?? ''] ?? 'Changed';
  return `${what}${s.by ? ` by ${s.by}` : ''}${s.at ? ` on ${fmtInstant(s.at)}` : ''}, second check pending.`;
}

const AI_CHECK_TEXT: Record<string, { text: string; tone: Tone }> = {
  supports: { text: 'AI checker: supports', tone: 'green' },
  partly: { text: 'AI checker: partly supports', tone: 'amber' },
  does_not_support: { text: 'AI checker: does not support', tone: 'red' },
};
export const aiCheckChip = (a?: AiCheck) => (a ? AI_CHECK_TEXT[a.verdict] ?? { text: `AI checker: ${a.verdict}`, tone: 'neutral' as Tone } : undefined);

// Risk reasons: amber for what makes a line high-risk, red for a report or a failure, purple for a return.
const RISK_TONE: Record<string, Tone> = {
  open_report: 'red', dated_due: 'amber', return: 'purple', prohibition: 'red', board_approval: 'amber', penalised_theme: 'purple',
  failed_check: 'red', ai_checker_partly: 'amber', ai_checker_does_not_support: 'red', second_check_failed: 'red', audit_failed: 'red', batch_reopened: 'amber',
  rbi_text_changed: 'amber', amendment_applied: 'amber', definition_changed: 'amber',
};

export type RiskChip = { key: string; text: string; tone: Tone };

/**
 * The queue row's chips: the server's risk reasons, then "1 check failed" or "All checks passed" from the automatic
 * checks (a failed check already named by a risk reason is not said twice).
 */
export function riskChips(item: Pick<ReviewItem, 'riskReasons' | 'checks'>): RiskChip[] {
  const chips: RiskChip[] = (item.riskReasons ?? []).map((r) => ({ key: r.code, text: r.label, tone: RISK_TONE[r.code] ?? 'neutral' }));
  const c = item.checks;
  if (c) {
    const values = [c.sentenceFound, c.factsMatch, c.meaningKept, c.dueRead];
    const failed = values.filter((v) => v === false).length;
    if (failed > 0) {
      if (!chips.some((x) => x.key === 'failed_check')) chips.push({ key: 'checks', text: failed === 1 ? '1 check failed' : `${failed} checks failed`, tone: 'red' });
    } else if (values.every((v) => v === true)) chips.push({ key: 'checks', text: 'All checks passed', tone: 'green' });
  }
  return chips;
}

/** "9 of 31 left", or "All 31 checked" when none is. */
export function progressText(p: ReviewProgress): string {
  if (p.left === 0) return `All ${p.total.toLocaleString('en-IN')} checked`;
  return `${p.left.toLocaleString('en-IN')} of ${p.total.toLocaleString('en-IN')} left`;
}

/** The keys and what they do, as listed on screen. */
export const SHORTCUTS_LINE = 'J / K to move · A accept · E edit · R reject · S split · N add missed';
