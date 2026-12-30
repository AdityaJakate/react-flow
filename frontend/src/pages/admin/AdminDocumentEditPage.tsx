import { useEffect, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type DocumentForm, type EndKind } from '../../api/admin';
import { Button, Card, ErrorState, LinkButton, Loading } from '../../components/ui';
import { AiRunsCard } from '../../features/aiRuns/AiRunsCard';
import { CandidatesCard } from '../../features/aiRuns/CandidatesCard';
import { DependenciesCard } from '../../features/documents/DependenciesCard';
import { useDeleteDocument, type DeleteStep } from '../../features/documents/useDeleteDocument';

// Withdrawn is an end, not a type: set it under "Ended" instead.
const TYPES = ['Act', 'Master Direction', 'Amendment', 'Circular', 'Notification', 'Draft'];
const END_KINDS: EndKind[] = ['Withdrawn', 'Superseded', 'Repealed'];
const DELETE_TEXT: Record<DeleteStep, string> = { idle: 'Delete', checking: 'Checking…', deleting: 'Deleting…' };
const EMPTY: DocumentForm = { code: '', type: 'Circular', title: '', issuedOn: new Date().toISOString().slice(0, 10), summary: [], todos: [], published: false };

export function AdminDocumentEditPage() {
  const { code } = useParams();
  const isNew = !code || code === 'new';
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['admin-doc', code], queryFn: () => adminApi.document(code!), enabled: !isNew });
  const [f, setF] = useState<DocumentForm>(EMPTY);
  const [rule, setRule] = useState('');
  const [ruleError, setRuleError] = useState<string>();

  useEffect(() => {
    if (isNew) {
      setF({ ...EMPTY, title: params.get('title') ?? '', sourceUrl: params.get('link') ?? undefined });
      setRule(JSON.stringify({ all: [{ attr: 'entityType', is: 'NBFC' }] }, null, 2));
    } else if (q.data) {
      setF(q.data);
      setRule(q.data.applicability ? JSON.stringify(q.data.applicability, null, 2) : '');
    }
  }, [isNew, q.data, params]);

  const save = useMutation({
    mutationFn: (body: DocumentForm) => (isNew ? adminApi.create(body) : adminApi.update(code!, body)),
    onSuccess: async (saved) => {
      await qc.invalidateQueries();
      const inboxId = params.get('inbox');
      if (isNew && inboxId) await adminApi.setInboxStatus(Number(inboxId), 'ADDED', saved.code);
      navigate('/admin');
    },
  });
  const remove = useDeleteDocument(code ?? '');

  if (!isNew && q.isLoading) return <Loading />;
  if (q.error) return <ErrorState error={q.error} />;

  const set = <K extends keyof DocumentForm>(k: K, v: DocumentForm[K]) => setF({ ...f, [k]: v });
  const submit = () => {
    let applicability: unknown = null;
    if (rule.trim()) {
      try { applicability = JSON.parse(rule); } catch { setRuleError('The rule is not valid JSON.'); return; }
    }
    setRuleError(undefined);
    save.mutate({ ...f, applicability });
  };
  const lines = (s: string) => s.split('\n');

  return (
    <div className="stack">
      <Card title={isNew ? 'Add document' : `Edit ${f.code}`}
            actions={!isNew && <LinkButton size="sm" icon="check" to={`/admin/documents/${encodeURIComponent(code!)}/completeness`}>Completeness and sign-off</LinkButton>}>
        <div className="form-grid">
          <label className="field"><span className="field-label">Code *</span>
            <input value={f.code} onChange={(e) => set('code', e.target.value)} disabled={!isNew} placeholder="e.g. kycA1" /></label>
          <label className="field"><span className="field-label">Type *</span>
            <select value={f.type} onChange={(e) => set('type', e.target.value)}>
              {(TYPES.includes(f.type) ? TYPES : [...TYPES, f.type]).map((t) => <option key={t}>{t}</option>)}</select></label>
          <label className="field field-wide"><span className="field-label">Title *</span><input value={f.title} onChange={(e) => set('title', e.target.value)} /></label>
          <label className="field"><span className="field-label">Short title</span><input value={f.shortTitle ?? ''} onChange={(e) => set('shortTitle', e.target.value)} /></label>
          <label className="field"><span className="field-label">Reference number</span><input value={f.refNo ?? ''} onChange={(e) => set('refNo', e.target.value)} /></label>
          <label className="field"><span className="field-label">Issued on *</span><input type="date" value={f.issuedOn} onChange={(e) => set('issuedOn', e.target.value)} /></label>
          <label className="field"><span className="field-label">Effective</span><input value={f.effectiveText ?? ''} onChange={(e) => set('effectiveText', e.target.value)} placeholder="e.g. 1 Jan 2027" /></label>
          <label className="field"><span className="field-label">In force from</span>
            <input type="date" value={f.effectiveOn ?? ''} onChange={(e) => set('effectiveOn', e.target.value || undefined)} />
            <span className="field-help">Leave empty to read it from the effective wording, or the issue date.</span></label>
          <label className="field"><span className="field-label">Status note</span><input value={f.status ?? ''} onChange={(e) => set('status', e.target.value)} placeholder="e.g. Open for comments till 31 Jan 2027" />
            <span className="field-help">The status itself is worked out from the dates.</span></label>
          <label className="field"><span className="field-label">Ended</span>
            <select value={f.endKind ?? ''} onChange={(e) => set('endKind', (e.target.value || undefined) as EndKind | undefined)}>
              <option value="">No, still current</option>
              {END_KINDS.map((k) => <option key={k} value={k}>{k}</option>)}
            </select></label>
          {f.endKind && <>
            <label className="field"><span className="field-label">Ended on</span>
              <input type="date" value={f.endedOn ?? ''} onChange={(e) => set('endedOn', e.target.value || undefined)} />
              <span className="field-help">Leave empty if RBI doesn't give a date.</span></label>
            <label className="field"><span className="field-label">Ended by (document code)</span>
              <input value={f.endedByCode ?? ''} onChange={(e) => set('endedByCode', e.target.value || undefined)} placeholder="e.g. md-13204" /></label>
          </>}
          <label className="field"><span className="field-label">Addressed to</span><input value={f.addressee ?? ''} onChange={(e) => set('addressee', e.target.value)} /></label>
          <label className="field field-wide"><span className="field-label">RBI page (https)</span><input value={f.sourceUrl ?? ''} onChange={(e) => set('sourceUrl', e.target.value)} /></label>
          <label className="field field-wide"><span className="field-label">One line</span><input value={f.line ?? ''} onChange={(e) => set('line', e.target.value)} /></label>
          <label className="field field-wide"><span className="field-label">Summary, one point per line</span>
            <textarea rows={4} value={f.summary.join('\n')} onChange={(e) => set('summary', lines(e.target.value))} /></label>
          <label className="field field-wide"><span className="field-label">What to check, one per line</span>
            <textarea rows={3} value={f.todos.join('\n')} onChange={(e) => set('todos', lines(e.target.value))} /></label>
          <label className="field"><span className="field-label">Deadline</span><input type="date" value={f.deadlineOn ?? ''} onChange={(e) => set('deadlineOn', e.target.value || undefined)} /></label>
          <label className="field"><span className="field-label">Deadline is for</span><input value={f.deadlineWhat ?? ''} onChange={(e) => set('deadlineWhat', e.target.value)} /></label>
          <label className="field field-wide"><span className="field-label">Who it applies to (JSON rule)</span>
            <textarea rows={7} className="mono" value={rule} onChange={(e) => setRule(e.target.value)} spellCheck={false} />
            <span className="field-help">Use all, any, not, and conditions like {'{"attr":"layer","in":["Middle Layer"]}'} or {'{"attr":"activities","has":"securitisation"}'}. Leave empty for everyone.</span>
            {ruleError && <span className="field-error">{ruleError}</span>}</label>
          <label className="field field-wide"><span className="field-label">Why it applies (shown when the rule matches)</span>
            <textarea rows={2} value={f.reason ?? ''} onChange={(e) => set('reason', e.target.value)} /></label>
          <label className="field field-wide"><span className="field-label">Why it may not apply (shown when the rule isn't matched)</span>
            <textarea rows={2} value={f.notReason ?? ''} onChange={(e) => set('notReason', e.target.value)} /></label>
          <label className="check field-wide"><input type="checkbox" checked={f.published} onChange={(e) => set('published', e.target.checked)} /><span>Visible to visitors</span></label>
        </div>
        {save.error && <ErrorState error={save.error} />}
        <div className="form-actions">
          {!isNew && (
            // aria-disabled, not disabled, so focus stays on the button and comes back to it when the confirm closes.
            <Button variant="danger" icon="trash" aria-disabled={remove.step !== 'idle'} onClick={remove.start}>{DELETE_TEXT[remove.step]}</Button>
          )}
          <Button onClick={() => navigate('/admin')}>Cancel</Button>
          <Button variant="primary" onClick={submit} disabled={save.isPending || !f.code || !f.title}>Save</Button>
        </div>
      </Card>
      {!isNew && <DependenciesCard code={code!} />}
      {!isNew && <AiRunsCard code={code!} />}
      {!isNew && <CandidatesCard code={code!} />}
    </div>
  );
}
