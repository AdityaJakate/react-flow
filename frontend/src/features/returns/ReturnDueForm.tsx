import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import type { DocumentSummary, RbiReturn } from '../../api/types';
import { Button, SelectField, TextAreaField, TextButton, TextField } from '../../components/ui';
import {
  DUE_TEXT_MAX, dueDocuments, dueFormStart, firstBadField, savedText, serverFieldError, validateDueForm,
  type DueFormErrors, type DueFormField, type DueFormValues,
} from './dueForm';

const FAILED = "Couldn't save. Your words are still here. Try again.";
const REMOVED = 'Removed. Readers see "Check the paragraph" again.';

/** The query keys a saved due date refreshes: the public list and the admin screen both read GET /api/returns. */
export const RETURNS_KEY = ['returns'] as const;

/**
 * An editor sets when a return is due, from the paragraph that says so: RBI's wording, the document and the
 * paragraph. The server reads the wording with the duties' parser; the status says how it read it.
 */
export function ReturnDueForm({ ret, documents }: { ret: RbiReturn; documents: DocumentSummary[] }) {
  const qc = useQueryClient();
  const [values, setValues] = useState<DueFormValues>(() => dueFormStart(ret));
  const [errors, setErrors] = useState<DueFormErrors>({});
  const [status, setStatus] = useState<string>();
  const refs = {
    dueText: useRef<HTMLTextAreaElement>(null), documentCode: useRef<HTMLSelectElement>(null), para: useRef<HTMLInputElement>(null),
  };
  const statusRef = useRef<HTMLParagraphElement>(null);
  const options = dueDocuments(documents, values.documentCode);

  const after = (e: unknown) => { if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] }); };
  const save = useMutation({
    mutationFn: () => adminApi.setReturnDue(ret.id, { dueText: values.dueText.trim(), documentCode: values.documentCode, para: values.para.trim() }),
    onSuccess: (row) => { setStatus(row.due ? savedText(row.due) : 'Saved.'); qc.invalidateQueries({ queryKey: RETURNS_KEY }); },
    onError: (e) => {
      after(e);
      const field = serverFieldError(e);
      if (field) { setErrors(field); refs[firstBadField(field)!].current?.focus(); }
    },
  });
  const clear = useMutation({
    mutationFn: () => adminApi.clearReturnDue(ret.id),
    onSuccess: () => { setStatus(REMOVED); qc.invalidateQueries({ queryKey: RETURNS_KEY }); },
    onError: after,
  });
  useEffect(() => { if (status) statusRef.current?.focus(); }, [status]);

  const set = (field: DueFormField, value: string) => {
    setValues((v) => ({ ...v, [field]: value }));
    setErrors((e) => ({ ...e, [field]: undefined }));
    setStatus(undefined);
  };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const found = validateDueForm(values);
    setErrors(found);
    const bad = firstBadField(found);
    if (bad) { refs[bad].current?.focus(); return; }
    save.mutate();
  };
  const failed = (save.isError && !serverFieldError(save.error) && !isSignedOut(save.error)) || (clear.isError && !isSignedOut(clear.error));
  const signedOut = isSignedOut(save.error) || isSignedOut(clear.error);

  return (
    <form className="stack due-form" onSubmit={submit} noValidate>
      <TextAreaField ref={refs.dueText} label="Due wording from RBI's text" rows={3} maxLength={DUE_TEXT_MAX} value={values.dueText}
                     error={errors.dueText} onChange={(e) => set('dueText', e.target.value)}
                     help={'Copy the words that say when it\'s due, like "within 15 days from the end of each quarter".'} />
      <SelectField ref={refs.documentCode} label="Document" value={values.documentCode} error={errors.documentCode}
                   onChange={(e) => set('documentCode', e.target.value)}>
        <option value="">Choose a document</option>
        {options.map((d) => <option key={d.code} value={d.code}>{d.shortTitle ?? d.title}</option>)}
      </SelectField>
      <TextField ref={refs.para} label="Paragraph" value={values.para} error={errors.para} help="As RBI numbers it, like 12 or 5.2."
                 onChange={(e) => set('para', e.target.value)} />
      {status && <p ref={statusRef} tabIndex={-1} role="status" className="callout callout-blue">{status}</p>}
      {signedOut && <p className="field-error" role="alert">You were signed out. Sign in again to save.</p>}
      {failed && <p className="field-error" role="alert">{FAILED}</p>}
      <div className="form-row">
        <Button variant="primary" type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save due date'}</Button>
        {ret.due && <TextButton onClick={() => clear.mutate()} disabled={clear.isPending}>Remove the due date</TextButton>}
      </div>
    </form>
  );
}
