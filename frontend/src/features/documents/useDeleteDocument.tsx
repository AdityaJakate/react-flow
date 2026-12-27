import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQueryClient } from '@tanstack/react-query';
import { adminApi, type DocumentDependencies } from '../../api/admin';
import { isSignedOut } from '../../api/errors';
import { confirmToast, notify } from '../../components/ui';
import { invalidateReports } from '../reports/reportKeys';
import { reviewKeys } from '../review/useReviewMutation';
import { DELETE_GROUP_LABELS, countsText, deleteGroups, dependencyKeys } from './dependencies';
import { dependenciesQuery } from './useDependencies';

/** The confirm's body: what goes with the document, or that the check failed. `deps` undefined: the check failed. */
export function DeleteSummary({ deps }: { deps?: DocumentDependencies }) {
  return (
    <>
      <p>This can't be undone.</p>
      {!deps ? <p>Couldn't check what goes with it.</p> : <>
        {deps.removedWithIt.length === 0 && <p>Nothing else goes with it.</p>}
        <dl className="toast-list">
          {deleteGroups(deps).map((g) => <div key={g.key}><dt>{DELETE_GROUP_LABELS.confirm[g.key]}</dt><dd>{countsText(g.counts)}</dd></div>)}
        </dl>
      </>}
    </>
  );
}

export type DeleteStep = 'idle' | 'checking' | 'deleting';

/** Where the documents list puts focus after a delete: its heading, as the deleted document's page is gone. */
export const FOCUS_DOCUMENTS_HEADING = 'documents-heading';

/**
 * Delete with a confirm toast that lists what goes with the document. Says how it went in a toast; on success it
 * goes back to the documents list, with focus on its heading. The question closes, as a no, if the page goes away.
 */
export function useDeleteDocument(code: string) {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const [step, setStep] = useState<DeleteStep>('idle');
  // A ref, not the step: it also covers the question being open, and a second press in the same tick.
  const busy = useRef(false);
  const leaving = useRef<AbortController>();
  useEffect(() => {
    const controller = new AbortController();
    leaving.current = controller;
    return () => controller.abort();
  }, []);

  const run = async (signal: AbortSignal) => {
    setStep('checking');
    const deps = await qc.fetchQuery(dependenciesQuery(code)).catch(() => undefined);
    setStep('idle');
    if (signal.aborted) return;
    const ok = await confirmToast({ title: `Delete ${code}?`, body: <DeleteSummary deps={deps} />, confirmLabel: 'Delete', danger: true, signal });
    if (!ok || signal.aborted) return;
    setStep('deleting');
    try {
      await adminApi.remove(code);
    } catch (e) {
      setStep('idle');
      if (isSignedOut(e)) qc.invalidateQueries({ queryKey: ['me'] });
      notify.error(`Couldn't delete ${code}.`, e instanceof Error ? e.message : undefined);
      return;
    }
    // Leave first, so the deleted document's own queries aren't read again, then drop them.
    navigate('/admin', { state: { focus: FOCUS_DOCUMENTS_HEADING } });
    notify.success(`Deleted ${code}.`);
    for (const key of [dependencyKeys.of(code), ['admin-doc', code], ['doc', code]]) qc.removeQueries({ queryKey: key });
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['admin-docs'] }),
      // Readers' lists of documents, and the duties and reports that went with it.
      qc.invalidateQueries({ queryKey: ['view'] }),
      qc.invalidateQueries({ queryKey: reviewKeys.queue }),
      invalidateReports(qc),
    ]);
  };

  const start = async () => {
    const signal = leaving.current?.signal;
    if (busy.current || !signal || signal.aborted) return;
    busy.current = true;
    try { await run(signal); } finally { busy.current = false; }
  };
  return { step, start };
}
