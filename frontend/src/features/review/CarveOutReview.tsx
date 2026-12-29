import { useEffect, useRef, useState } from 'react';
import { ApiError } from '../../api/client';
import { adminApi, type CarveOutDecision, type ReviewItem } from '../../api/admin';
import { whereCited } from '../../api/format';
import { carveOutConfirmedLine, carveOutEffect, carveOutLine, isExclusion } from '../../components/CarveOutNotice';
import { Button, TextAreaField } from '../../components/ui';
import { useReviewMutation } from './useReviewMutation';

export const CARVE_OUT_NOTE_MAX = 500;
export const SET_ASIDE_LINE = "Set aside: who it covers stays as before. The note is kept in its history.";

/** 400 and 409 carry the server's own words ("This carve-out is already confirmed."). */
const failure = (e: unknown) => (e instanceof ApiError && e.status === 404 ? "This server can't save carve-outs yet."
  : e instanceof ApiError && (e.status === 400 || e.status === 409) ? e.message : "Couldn't save. Try again.");

/**
 * RBI's sentence that may narrow who the duty covers, for an editor to confirm. Confirming changes who the duty covers in
 * the register; setting it aside needs a note, and the server then sends no carve-out at all. Until then readers see
 * "Who it covers may be narrower". After either answer the keyboard goes to the line that says what was decided.
 */
export function CarveOutReview({ item }: { item: ReviewItem }) {
  const c = item.carveOut;
  const [note, setNote] = useState('');
  const [noteError, setNoteError] = useState<string>();
  const [decided, setDecided] = useState<CarveOutDecision['decision']>();
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const result = useRef<HTMLParagraphElement>(null);
  const save = useReviewMutation(item.code, (d: CarveOutDecision) => adminApi.decideCarveOut(item.code, d), 'Carve-out saved');
  useEffect(() => { if (decided) result.current?.focus(); }, [decided, c?.confirmed]);
  const decide = (d: CarveOutDecision) => save.mutate(d, { onSuccess: () => setDecided(d.decision) });
  if (c?.confirmed) {
    return <p ref={result} tabIndex={-1} className="callout callout-green small">{carveOutConfirmedLine(c)}. An editor confirmed it.</p>;
  }
  if (!c) return decided === 'reject' ? <p ref={result} tabIndex={-1} className="callout small">{SET_ASIDE_LINE}</p> : null;
  const reject = () => {
    if (!note.trim()) { setNoteError('Say why it doesn\'t narrow who this duty covers.'); noteRef.current?.focus(); return; }
    decide({ decision: 'reject', note: note.trim() });
  };
  const where = whereCited(c.address);
  return (
    <div className="carve-out-review stack">
      <p className="callout callout-amber small" role="note">
        {carveOutLine(c)}.{c.entityTypes?.length ? ` ${isExclusion(c) ? 'It leaves out' : 'It names'}: ${c.entityTypes.join(', ')}.` : ''} Readers see that line until you decide.
      </p>
      <TextAreaField ref={noteRef} label="Note (needed if it doesn't narrow it)" rows={2} maxLength={CARVE_OUT_NOTE_MAX} value={note} error={noteError}
                     onChange={(e) => { setNote(e.target.value); setNoteError(undefined); }} />
      <div className="form-row">
        <Button variant="primary" icon="check" disabled={save.isPending}
                onClick={() => decide({ decision: 'confirm', ...(note.trim() ? { note: note.trim() } : {}) })}>
          Confirm: {carveOutEffect(c)}
        </Button>
        <Button disabled={save.isPending} onClick={reject}>It doesn't narrow it</Button>
      </div>
      <p className="small muted">Confirming changes who this duty covers in the register{where ? `, citing ${where}` : ''}, and is kept in its history.</p>
      {save.isError && <p className="field-error" role="alert">{failure(save.error)}</p>}
    </div>
  );
}
