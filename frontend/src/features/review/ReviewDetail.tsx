import { whereCited } from '../../api/format';
import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type ReviewItem, type Verdict, type VerdictRequest, type VerdictResult } from '../../api/admin';
import { Button, ErrorState, Loading, SelectField, TextAreaField, TextButton, notify } from '../../components/ui';
import { AiLineFields } from './AiLineFields';
import { AddDutyForm, MergeForm, SplitForm } from './DutyForms';
import { SuccessorLine } from '../successors/SuccessorLine';
import { HistorySection } from './HistorySection';
import { CoversSection, ReportsSection, TextBeside } from './ReviewSections';
import { reviewedSentence } from './review';
import { reviewKeys } from './useReviewMutation';
import { useAddDuty, useVerdict, verdictError } from './useVerdict';
import {
  DEFAULT_REASONS, NOTE_MAX, RECORD_LINE, changesOf, draftOf, hasChanges, needsNote, pendingText, reasonErrors, secondCheckNote,
  type Draft,
} from './verdicts';

/** What the page's keyboard shortcuts press. */
export type DetailHandle = { accept: () => void; saveEdit: () => void; reject: () => void; split: () => void; addMissed: () => void };

type Props = {
  code: string;
  onBack: () => void;
  /** A verdict went through: the page opens the next line and says so. */
  onDecided: (item: ReviewItem, result: VerdictResult, request: VerdictRequest) => void;
  /** Work through this duty's document, one line after another. */
  onWorkDocument?: (documentCode: string) => void;
  /**
   * The signed-in editor, who can't second-check their own change. Undefined while it is still being read: the second
   * check's pass and fail wait until it is known.
   */
  me?: string;
};

/** One duty to decide on: RBI's text beside the AI line as fields, the verdicts, who it covers, its reports and its history. */
export const ReviewDetail = forwardRef<DetailHandle, Props>(function ReviewDetail({ code, onBack, ...rest }, ref) {
  const q = useQuery({ queryKey: reviewKeys.item(code), queryFn: () => adminApi.reviewItem(code) });
  return (
    <div className="review-detail">
      <Button size="sm" variant="ghost" icon="chevronLeft" className="review-back" onClick={onBack}>Back to the queue</Button>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} />
        // Keyed by the line it shows: a new line, or the same line after a change, starts with its own fields.
        : <DetailBody ref={ref} key={`${code}-${q.data!.aiLineSha ?? ''}-${q.data!.reviewState}`} item={q.data!} {...rest} />}
    </div>
  );
});

type Panel = 'split' | 'merge' | 'add';
type Errors = { reason?: string; note?: string; form?: string };

const RETIRED_TEXT: Record<string, string> = { rejected: 'Rejected', split: 'Split into other duties', merged: 'Merged into another duty' };
const REOPENED_TEXT: Record<string, string> = {
  second_check_failed: 'Back to check: the second check failed.',
  audit_failed: 'Back to check: the blind audit found an error.',
  batch_reopened: 'Back to check: a line in its batch failed the audit, so the whole batch reopened.',
  rbi_text_changed: "Back to check: RBI's text of its paragraph changed, and the quoted sentence is no longer there as it was.",
  amendment_applied: 'Back to check: an amendment changed the text of its paragraph, and the quoted sentence is no longer there as it was.',
  definition_changed: 'Back to check: the definition of a term it uses changed.',
};

const DetailBody = forwardRef<DetailHandle, Omit<Props, 'code' | 'onBack'> & { item: ReviewItem }>(function DetailBody(
  { item, onDecided, onWorkDocument, me }, ref) {
  const heading = useRef<HTMLHeadingElement>(null);
  const reasonRef = useRef<HTMLSelectElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  useEffect(() => heading.current?.focus(), []);

  const reasonsQ = useQuery({ queryKey: ['review-reasons'], queryFn: adminApi.reviewReasons, staleTime: 3600_000, retry: false });
  const reasons = reasonsQ.data?.length ? reasonsQ.data : DEFAULT_REASONS;
  const [draft, setDraft] = useState<Draft>(() => draftOf(item));
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [panel, setPanel] = useState<Panel>();
  // The duties picked in the Merge form, for the second-check note.
  const [mergePicked, setMergePicked] = useState<ReviewItem[]>([]);
  // The buttons that open Split, Merge and Add: a closed form gives the keyboard back to its own button.
  const triggers = useRef<Partial<Record<Panel, HTMLButtonElement | null>>>({});
  const closePanel = () => {
    const from = panel;
    setPanel(undefined);
    if (from) setTimeout(() => triggers.current[from]?.focus(), 0);
  };

  const verdict = useVerdict(item, (result, request) => { setPanel(undefined); onDecided(item, result, request); });
  const add = useAddDuty(item, (result) => {
    closePanel();
    notify.success(result.message ?? 'Duty added.', `New code: ${result.code}`);
  });
  const busy = verdict.isPending || add.isPending;

  const changes = changesOf(item, draft);
  const pending = item.secondCheck?.state === 'pending';
  const retired = !!item.retiredAt || !!item.retiredReason || !!item.successor;
  const reviewed = item.reviewState === 'reviewed';
  const ownChange = pending && !!me && item.secondCheck?.by === me;
  // Pass and fail stay off for the editor who made the change, and until we know who is signed in.
  const cantSecondCheck = ownChange || !me;
  const locked = pending || retired;

  const decide = (v: Verdict, extra: Partial<VerdictRequest> = {}) => {
    const reasonCode = reason || undefined;
    const found = reasonErrors(v, reasonCode, note, reasons);
    setErrors(found);
    if (found.reason) { reasonRef.current?.focus(); return; }
    if (found.note) { noteRef.current?.focus(); return; }
    verdict.mutate({ verdict: v, ...(reasonCode ? { reasonCode } : {}), ...(note.trim() ? { note: note.trim() } : {}), ...extra });
  };
  /** A verdict that needs the line as it is: not while a second check waits or once it is retired. */
  const open = (then: () => void) => () => {
    if (busy) return;
    if (retired) { setErrors({ form: 'This line is retired. Only Take back works on a rejected line.' }); return; }
    if (pending) { setErrors({ form: 'This line waits for a second check: pass it, fail it, or take it back.' }); return; }
    then();
  };
  const accept = open(() => {
    if (reviewed) { setErrors({ form: 'This line is already checked. Take the review back to check it again.' }); return; }
    if (hasChanges(changes)) { setErrors({ form: 'You changed the line. Press Save edit to keep your changes, or undo them before you accept.' }); return; }
    decide('accept');
  });
  const saveEdit = open(() => {
    if (!hasChanges(changes)) { setErrors({ form: 'Change a field first, then save the edit.' }); return; }
    decide('edit', { changes });
  });
  const reject = open(() => decide('reject'));
  const split = open(() => setPanel('split'));
  const merge = open(() => { setMergePicked([]); setPanel('merge'); });
  const addMissed = () => setPanel('add');
  useImperativeHandle(ref, () => ({ accept, saveEdit, reject, split, addMissed }));

  const hint = locked ? undefined : secondCheckNote(item, changes, panel === 'merge' ? mergePicked : undefined);
  const failure = verdict.isError ? verdictError(verdict.error) : add.isError ? verdictError(add.error) : undefined;

  return (
    <>
      <header className="review-head">
        <h2 ref={heading} tabIndex={-1}>{item.title} <span className="mono muted">{item.code}</span></h2>
        <p className="small muted">
          <Link to={`/documents/${encodeURIComponent(item.documentCode)}?tab=obligations#ob-${encodeURIComponent(item.code)}`}>{item.documentTitle}</Link>
          {whereCited(item.address, item.para) ? ` · ${whereCited(item.address, item.para)}` : ''}
        </p>
        <p className="small review-head-links">
          {onWorkDocument && <TextButton onClick={() => onWorkDocument(item.documentCode)}>Work through this document</TextButton>}
          <Link to={`/admin/documents/${encodeURIComponent(item.documentCode)}/completeness`}>Completeness and sign-off</Link>
        </p>
        {item.reopenedReason && <p className="callout callout-amber small">{REOPENED_TEXT[item.reopenedReason] ?? 'Back to check.'}</p>}
      </header>
      <TextBeside item={item} aiLine={
        <AiLineFields draft={draft} onChange={(d) => { setDraft(d); setErrors({}); }} locked={item.lockedFields} readOnly={locked}
                      withBearer={item.bearer !== undefined} />
      } />

      <section className="review-section verdicts" aria-label="Decide">
        {retired ? (
          <div className="verdict-row">
            <p>Retired: {RETIRED_TEXT[item.retiredReason ?? ''] ?? 'no longer in the register'}{item.replacedBy?.length ? ` (${item.replacedBy.join(', ')})` : ''}.</p>
            {item.successor && <SuccessorLine successor={item.successor} to={(c) => `/admin/review?ob=${encodeURIComponent(c)}`} />}
            {item.successor?.kind === 'unknown' && <Link className="small" to="/admin/successors">Settle where it went</Link>}
            {!item.successor && (item.retiredReason ?? 'rejected') === 'rejected' && <Button icon="refresh" disabled={busy} onClick={() => decide('take_back')}>Take back</Button>}
          </div>
        ) : pending ? (
          <div className="stack">
            <p className="callout callout-amber">{pendingText(item.secondCheck!)}{ownChange && ' You made this change, so another editor checks it.'}</p>
            <div className="verdict-row">
              <Button variant="primary" icon="check" disabled={busy || cantSecondCheck} onClick={() => decide('second_check_pass')}>Second check: pass</Button>
              <Button variant="danger" icon="x" disabled={busy || cantSecondCheck} onClick={() => decide('second_check_fail')}>Second check: fail</Button>
              <Button icon="refresh" disabled={busy} onClick={() => decide('take_back')}>Take back</Button>
            </div>
          </div>
        ) : (
          <div className="verdict-row">
            {reviewed && <p className="muted">{reviewedSentence(item)}</p>}
            {reviewed
              ? <Button icon="refresh" disabled={busy} onClick={() => decide('take_back')}>{verdict.isPending && verdict.variables?.verdict === 'take_back' ? 'Taking back…' : 'Take review back'}</Button>
              : <Button variant="primary" icon="check" disabled={busy} onClick={accept} aria-keyshortcuts="A">Accept (A)</Button>}
            <Button icon="edit" disabled={busy} onClick={saveEdit} aria-keyshortcuts="E">Save edit (E)</Button>
            <Button ref={(el) => { triggers.current.split = el; }} disabled={busy} onClick={split} aria-keyshortcuts="S" aria-expanded={panel === 'split'}>Split (S)</Button>
            <Button ref={(el) => { triggers.current.merge = el; }} disabled={busy} onClick={merge} aria-expanded={panel === 'merge'}>Merge</Button>
            <Button ref={(el) => { triggers.current.add = el; }} icon="plus" disabled={busy} onClick={addMissed} aria-keyshortcuts="N" aria-expanded={panel === 'add'}>Add missed duty (N)</Button>
            <Button variant="danger" icon="x" disabled={busy} onClick={reject} aria-keyshortcuts="R">Reject (R)</Button>
          </div>
        )}
        {!retired && (
          <div className="ai-line-grid verdict-reason">
            <SelectField ref={reasonRef} label={pending ? 'Reason (needed to fail a second check)' : 'Reason (needed for edit, split, merge or reject)'}
                         value={reason} error={errors.reason} onChange={(e) => { setReason(e.target.value); setErrors({}); }}>
              <option value="">Pick a reason</option>
              {reasons.map((r) => <option key={r.code} value={r.code}>{r.label}</option>)}
            </SelectField>
            <TextAreaField ref={noteRef} label={needsNote(reason, reasons) ? 'Note (needed: say why)' : 'Note (optional)'} rows={2} maxLength={NOTE_MAX}
                           value={note} error={errors.note} onChange={(e) => { setNote(e.target.value); setErrors({}); }} />
          </div>
        )}
        {hint && <p className="callout callout-amber small" role="note">{hint}</p>}
        {errors.form && <p className="field-error" role="alert">{errors.form}</p>}
        {failure && <p className="field-error" role="alert">{failure}</p>}
        {panel === 'split' && <SplitForm item={item} busy={busy} onCancel={closePanel} onSubmit={(parts) => decide('split', { splitInto: parts })} />}
        {panel === 'merge' && <MergeForm item={item} busy={busy} onCancel={closePanel} onPick={setMergePicked}
                                         onSubmit={(codes) => decide('merge', { mergeWith: codes, ...(hasChanges(changes) ? { changes } : {}) })} />}
        {panel === 'add' && <AddDutyForm item={item} busy={busy} onCancel={closePanel}
                                         onSubmit={(d) => add.mutate({ ...d, reasonCode: reason || null, note: note.trim() || null })} />}
        <p className="small muted">{RECORD_LINE}</p>
      </section>

      <CoversSection item={item} />
      <ReportsSection item={item} />
      <HistorySection code={item.code} />
    </>
  );
});
