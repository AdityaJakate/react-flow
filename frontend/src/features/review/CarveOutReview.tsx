import { useRef, useState } from 'react';
import { ApiError } from '../../api/client';
import { adminApi, type CarveOutDecision, type ReviewItem } from '../../api/admin';
import { whereCited } from '../../api/format';
import { carveOutConfirmedLine, carveOutLine } from '../../components/CarveOutNotice';
import { Button, TextAreaField } from '../../components/ui';
import { useReviewMutation } from './useReviewMutation';

export const CARVE_OUT_NOTE_MAX = 500;

const failure = (e: unknown) => (e instanceof ApiError && e.status === 404 ? "This server can't save carve-outs yet."
  : e instanceof ApiError && e.status === 400 ? e.message : "Couldn't save. Try again.");

/**
 * RBI's sentence that may narrow who the duty covers, for an editor to confirm. Confirming changes who the duty covers in
 * the register; setting it aside needs a note. Until then readers see "Who it covers may be narrower".
 */
export function CarveOutReview({ item }: { item: ReviewItem }) {
  const c = item.carveOut;
  const [note, setNote] = useState('');
  const [noteError, setNoteError] = useState<string>();
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const save = useReviewMutation(item.code, (d: CarveOutDecision) => adminApi.decideCarveOut(item.code, d), 'Carve-out saved');
  if (!c) return null;
  if (c.confirmed) return <p className="callout callout-green small">{carveOutConfirmedLine(c)}. An editor confirmed it.</p>;
  const reject = () => {
    if (!note.trim()) { setNoteError('Say why it doesn\'t narrow who this duty covers.'); noteRef.current?.focus(); return; }
    save.mutate({ decision: 'reject', note: note.trim() });
  };
  const where = whereCited(c.address);
  return (
    <div className="carve-out-review stack">
      <p className="callout callout-amber small" role="note">
        {carveOutLine(c)}.{c.entityTypes?.length ? ` It names: ${c.entityTypes.join(', ')}.` : ''} Readers see that line until you decide.
      </p>
      <TextAreaField ref={noteRef} label="Note (needed if it doesn't narrow it)" rows={2} maxLength={CARVE_OUT_NOTE_MAX} value={note} error={noteError}
                     onChange={(e) => { setNote(e.target.value); setNoteError(undefined); }} />
      <div className="form-row">
        <Button variant="primary" icon="check" disabled={save.isPending}
                onClick={() => save.mutate({ decision: 'confirm', ...(note.trim() ? { note: note.trim() } : {}) })}>
          Confirm: it covers only {c.entityTypes?.length ? c.entityTypes.join(', ') : 'those RBI names'}
        </Button>
        <Button disabled={save.isPending} onClick={reject}>It doesn't narrow it</Button>
      </div>
      <p className="small muted">Confirming changes who this duty covers in the register{where ? `, citing ${where}` : ''}, and is kept in its history.</p>
      {save.isError && <p className="field-error" role="alert">{failure(save.error)}</p>}
    </div>
  );
}
