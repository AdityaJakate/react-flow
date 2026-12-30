import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { adminApi, type AuditItem, type DutyTypeStats, type ReviewStats } from '../../api/admin';
import { countOf, fmtInstant, whereCited } from '../../api/format';
import {
  Button, Card, DataTable, EmptyState, ErrorState, Loading, SelectField, TabPanel, Tabs, TextAreaField, notify, type Column,
} from '../../components/ui';
import { TextBeside } from '../../features/review/ReviewSections';
import { blindItem } from '../../features/review/review';
import { oneEditorNote, modeText, rateText, rulesLine, sampleText, typeName } from '../../features/review/stats';
import { reviewKeys } from '../../features/review/useReviewMutation';
import { refreshAfterVerdict, verdictError } from '../../features/review/useVerdict';
import { DEFAULT_REASONS, NOTE_MAX, pendingText, reasonErrors } from '../../features/review/verdicts';
import { usePageTitle } from '../../hooks/usePageTitle';
import { useUrlState } from '../../hooks/useUrlState';

type Tab = 'second' | 'audit' | 'stats';
const TABS: Tab[] = ['second', 'audit', 'stats'];
const OLDER = "This server doesn't keep second checks and audits yet.";
const isOlder = (e: unknown) => e instanceof ApiError && e.status === 404;

/**
 * Lines that wait for a second editor, the blind audit of accepted lines (which hides who accepted them), and the error
 * rates per duty type that decide when high-risk lines need a second check.
 */
export function AdminChecksPage() {
  usePageTitle('Second checks and audit');
  const { get, set } = useUrlState();
  const asked = get('tab') as Tab | undefined;
  const tab: Tab = asked && TABS.includes(asked) ? asked : 'second';
  const second = useQuery({ queryKey: [...reviewKeys.secondChecks, 'list'], queryFn: () => adminApi.secondChecks(0, 50), retry: false });
  const audit = useQuery({ queryKey: [...reviewKeys.auditQueue], queryFn: () => adminApi.auditQueue(0, 20), retry: false });
  const items = [
    { id: 'second', label: 'Second checks', count: second.data?.total },
    { id: 'audit', label: 'Blind audit', count: audit.data?.total },
    { id: 'stats', label: 'Review stats' },
  ];
  return (
    <div className="stack">
      <Tabs id="checks" label="Second checks and audit" items={items} active={tab} onChange={(t) => set({ tab: t === 'second' ? undefined : t })} />
      <TabPanel tabsId="checks" active={tab}>
        {tab === 'second' && <SecondChecks q={second} />}
        {tab === 'audit' && <Audit q={audit} />}
        {tab === 'stats' && <Stats />}
      </TabPanel>
    </div>
  );
}

type SecondQ = ReturnType<typeof useQuery<Awaited<ReturnType<typeof adminApi.secondChecks>>>>;

function SecondChecks({ q }: { q: SecondQ }) {
  if (q.isLoading) return <Loading label="Loading second checks" />;
  if (isOlder(q.error)) return <p className="muted">{OLDER}</p>;
  if (q.error) return <ErrorState error={q.error} />;
  const d = q.data!;
  const note = oneEditorNote(d.editors, d.note);
  return (
    <Card title="Waiting for your second check" padded={false}>
      <div className="card-body stack">
        <p className="small muted">Another editor changed these lines, rejected or merged away a high-risk one, or accepted a high-risk one while its duty type
          needs full checks. Open one to pass or fail it. You can't second-check your own change.</p>
        {note && <p className="callout callout-amber small">{note}</p>}
        {(d.yours ?? 0) > 0 && <p className="small">{d.yours === 1 ? '1 of your own changes waits' : `${d.yours!.toLocaleString('en-IN')} of your own changes wait`} for another editor.</p>}
      </div>
      {d.items.length === 0 ? <EmptyState icon="check" title="No second checks waiting for you." /> : (
        <ul className="rows">
          {d.items.map((x) => (
            <li key={x.code} className="row">
              <div className="row-main">
                <Link className="row-title" to={`/admin/review?ob=${encodeURIComponent(x.code)}`}>{x.title}</Link>
                <p className="small muted">{x.documentTitle}{x.address ? ` · ${whereCited(x.address)}` : ''} · {x.code}</p>
                {x.secondCheck && <p className="small">{pendingText(x.secondCheck)}</p>}
              </div>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

const AUDIT_CARD = 'audit-card';
const AUDIT_TOP = 'audit-top';

type AuditQ = ReturnType<typeof useQuery<Awaited<ReturnType<typeof adminApi.auditQueue>>>>;

/** One sampled line at a time, RBI's text beside it, with Pass or Fail. Who accepted it is hidden. */
function Audit({ q }: { q: AuditQ }) {
  if (q.isLoading) return <Loading label="Loading the audit" />;
  if (isOlder(q.error)) return <p className="muted">{OLDER}</p>;
  if (q.error) return <ErrorState error={q.error} />;
  const d = q.data!;
  const note = oneEditorNote(d.editors, d.note);
  const current = d.items[0];
  return (
    <div className="stack" id={AUDIT_TOP} tabIndex={-1}>
      <p className="small muted">A sample of accepted lines, checked again without knowing who accepted them. A fail sends the line back to check;
        a fail on a batch-accepted line reopens its whole batch.</p>
      {note && <p className="callout callout-amber small">{note}</p>}
      {(d.hiddenYours ?? 0) > 0 && <p className="small">{d.hiddenYours === 1 ? '1 sampled line is yours, so another editor audits it.'
        : `${d.hiddenYours!.toLocaleString('en-IN')} sampled lines are yours, so another editor audits them.`}</p>}
      {!current ? <EmptyState icon="check" title="Nothing to audit now." /> : <AuditCard key={current.id} a={current} left={d.total} />}
    </div>
  );
}

function AuditCard({ a, left }: { a: AuditItem; left: number }) {
  const duty = blindItem(a.duty);
  const qc = useQueryClient();
  const [failing, setFailing] = useState(false);
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; note?: string }>({});
  const send = useMutation({
    mutationFn: (verdict: 'pass' | 'fail') => adminApi.audit(a.id, verdict === 'pass' ? { verdict } : { verdict, reasonCode: reason, ...(note.trim() ? { note: note.trim() } : {}) }),
    onSuccess: async (r) => {
      notify.success(r.message ?? (r.verdict === 'pass' ? 'Audit passed.' : 'Audit failed. The line is back in the queue.'),
        r.batchReopened ? `The whole batch reopened: ${r.reopened.length} lines.` : undefined);
      await refreshAfterVerdict(qc, r.reopened.length ? r.reopened : [r.code], a.duty.documentCode);
      // The next sampled line replaces this one: the keyboard goes to it, or to the audit's top when none is left.
      setTimeout(() => (document.getElementById(AUDIT_CARD) ?? document.getElementById(AUDIT_TOP))?.focus(), 0);
    },
  });
  const fail = (e: FormEvent) => {
    e.preventDefault();
    const found = reasonErrors('audit_fail', reason || undefined, note, DEFAULT_REASONS);
    setErrors(found);
    if (!found.reason && !found.note) send.mutate('fail');
  };
  return (
    <Card id={AUDIT_CARD} title={`Audit: ${a.duty.title}`} actions={<span className="small muted">{left.toLocaleString('en-IN')} waiting</span>}>
      <div className="stack">
        <p className="small muted">{sampleText(a.sampleKind)}{a.sampledAt ? ` · sampled ${fmtInstant(a.sampledAt)}` : ''} · {a.duty.documentTitle}{a.duty.address ? ` · ${whereCited(a.duty.address)}` : ''}</p>
        <TextBeside item={duty} />
        {send.isError && <p className="field-error" role="alert">{verdictError(send.error)}</p>}
        {failing ? (
          <form className="stack" onSubmit={fail} noValidate>
            <SelectField label="What is wrong" value={reason} error={errors.reason} autoFocus onChange={(e) => { setReason(e.target.value); setErrors({}); }}>
              <option value="">Pick a reason</option>
              {DEFAULT_REASONS.map((r) => <option key={r.code} value={r.code}>{r.label}</option>)}
            </SelectField>
            <TextAreaField label="Note" rows={2} maxLength={NOTE_MAX} value={note} error={errors.note} onChange={(e) => { setNote(e.target.value); setErrors({}); }} />
            <div className="form-row">
              <Button variant="danger" type="submit" disabled={send.isPending}>Fail the audit</Button>
              <Button variant="ghost" onClick={() => setFailing(false)}>Cancel</Button>
            </div>
          </form>
        ) : (
          <div className="form-row">
            <Button variant="primary" icon="check" disabled={send.isPending} onClick={() => send.mutate('pass')}>Pass: the line is right</Button>
            <Button variant="danger" icon="x" disabled={send.isPending} onClick={() => setFailing(true)}>Fail…</Button>
          </div>
        )}
      </div>
    </Card>
  );
}

function Stats() {
  const q = useQuery({ queryKey: reviewKeys.stats, queryFn: adminApi.reviewStats, retry: false });
  if (q.isLoading) return <Loading label="Loading review stats" />;
  if (isOlder(q.error)) return <p className="muted">{OLDER}</p>;
  if (q.error) return <ErrorState error={q.error} />;
  const s = q.data!;
  const note = oneEditorNote(s.editors, undefined);
  return (
    <div className="stack">
      <Card title="Audit errors by duty type" padded={false}>
        <DataTable rows={s.types} columns={statColumns(s.rules)} rowKey={(t) => String(t.dutyType)} pageSize={20} caption="Accepted lines, audits and errors by duty type" />
      </Card>
      <Card title="Batch accept and rules">
        <p>{batchLine(s.batch)} {s.openAudits.toLocaleString('en-IN')} audits are open.</p>
        {note && <p className="callout callout-amber small">{note}</p>}
        <p className="small muted">{rulesLine(s.rules)}</p>
      </Card>
    </div>
  );
}

const batchLine = (b: ReviewStats['batch']) => (b.enabled
  ? `Batch accept is on: ${b.batchesAccepted.toLocaleString('en-IN')} batches accepted; ${rateText(b.errorRate30)} audit errors in the last 30 days.`
  : `Batch accept is off. ${b.reason ?? ''}`.trim());

function statColumns(rules: ReviewStats['rules']): Column<DutyTypeStats>[] {
  return [
    { key: 'type', header: 'Duty type', narrow: 'title', render: (t) => typeName(t.dutyType), sortValue: (t) => typeName(t.dutyType) },
    { key: 'accepted', header: 'Accepted', align: 'right', render: (t) => t.accepted.toLocaleString('en-IN'), sortValue: (t) => t.accepted },
    { key: 'audited', header: 'Audited', align: 'right', render: (t) => `${t.audited.toLocaleString('en-IN')} (${countOf(t.auditErrors, 'error', 'errors')})`, sortValue: (t) => t.audited },
    { key: 'rate', header: 'Error rate', align: 'right', render: (t) => rateText(t.errorRate), sortValue: (t) => t.errorRate ?? -1 },
    { key: 'rate30', header: 'Last 30 days', align: 'right', render: (t) => rateText(t.errorRate30), sortValue: (t) => t.errorRate30 ?? -1 },
    { key: 'mode', header: 'High-risk lines', render: (t) => <>{modeText(t, rules)}{t.why && <span className="cell-sub">{t.why}</span>}</> },
    { key: 'pending', header: 'Second checks waiting', align: 'right', render: (t) => t.pendingSecondChecks.toLocaleString('en-IN'), sortValue: (t) => t.pendingSecondChecks },
  ];
}
