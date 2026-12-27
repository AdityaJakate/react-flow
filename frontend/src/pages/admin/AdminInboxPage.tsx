import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminApi, type InboxRow } from '../../api/admin';
import { fmtDate } from '../../api/format';
import { Badge, Button, Card, ConfirmButton, DataTable, ErrorState, LinkButton, Loading, Segmented, type Column } from '../../components/ui';
import { SPEND_CREDITS } from './jobs/jobText';

/** Reading RBI's own pages: full text for each document, and new notifications. Runs nightly on the server. */
function RbiImportCard() {
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['rbi-import'], queryFn: adminApi.rbiImportStatus, refetchInterval: (r) => (r.state.data?.running ? 10_000 : false) });
  const start = useMutation({ mutationFn: adminApi.startRbiImport, onSuccess: () => qc.invalidateQueries({ queryKey: ['rbi-import'] }) });
  const s = q.data;
  return (
    <Card title="Full text from RBI's pages"
          actions={<Button size="sm" icon="refresh" onClick={() => start.mutate()} disabled={start.isPending || s?.running}>
            {s?.running ? 'Reading RBI pages' : 'Read now'}</Button>}>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : s && (
        <>
          <p className="muted small">Each night the server reads the text of every RBI document here, splits it into chapters and paragraphs, and adds new notifications. It waits a few seconds between pages.</p>
          <div className="badges">{Object.entries(s.documents).map(([k, v]) => <Badge key={k} tone={k === 'Loaded' ? 'green' : k === 'Failed' ? 'red' : 'neutral'}>{k}: {v}</Badge>)}</div>
          <p className="muted small">Next notification id to check: {s.nextNotificationId}</p>
        </>
      )}
    </Card>
  );
}

const AI_NAMES: Record<string, string> = {
  claude: 'Claude', openai: 'ChatGPT', gemini: 'Gemini', deepseek: 'DeepSeek', qwen: 'Qwen', custom: 'Custom model',
};

export function AiCard() {
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['ai-simplify'], queryFn: adminApi.aiStatus, refetchInterval: (r) => (r.state.data?.running ? 10_000 : false) });
  const start = useMutation({ mutationFn: adminApi.startAi, onSuccess: () => qc.invalidateQueries({ queryKey: ['ai-simplify'] }) });
  const s = q.data;
  const last = s?.lastRun;
  return (
    <Card title="AI summaries, obligations and penalties"
          actions={<ConfirmButton ask blocked={start.isPending || !!s?.running || !s?.keySet} onConfirm={() => start.mutate()}
                                  {...SPEND_CREDITS} icon="sparkle">
            {s?.running ? 'Simplifying' : 'Simplify now'}</ConfirmButton>}>
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : s && (
        <>
          {!s.keySet
            ? <p className="muted small">{`Off. ${s.problem ? `${s.problem} ` : ''}Set a key for Claude, ChatGPT, Gemini, DeepSeek, Qwen or another model on the server. Each document costs API credits.`}</p>
            : <p className="muted small">{`Each night ${AI_NAMES[s.provider] ?? s.provider} (${s.model}) reads documents whose full text is in, newest first, and writes a plain summary, what it changes, its obligations and any penalties the text states. Each point cites RBI's paragraph. Pressing the button costs API credits.`}</p>}
          <div className="badges">{Object.entries(s.documents).map(([k, v]) => <Badge key={k} tone={k === 'Done' ? 'green' : k === 'Failed' ? 'red' : 'neutral'}>{k}: {v}</Badge>)}</div>
          {last?.finishedAt && <p className="muted small">Last run: {Object.entries(last.outcomes ?? {}).map(([k, v]) => `${k} ${v}`).join(', ') || 'nothing to do'} · {(last.inputTokens ?? 0).toLocaleString()} tokens in, {(last.outputTokens ?? 0).toLocaleString()} out{last.error ? ` · ${last.error}` : ''}</p>}
        </>
      )}
    </Card>
  );
}

export function AdminInboxPage() {
  const qc = useQueryClient();
  const [status, setStatus] = useState<'NEW' | 'ALL'>('NEW');
  const q = useQuery({ queryKey: ['inbox', status], queryFn: () => adminApi.inbox(status) });
  const refresh = useMutation({ mutationFn: adminApi.refreshInbox, onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }) });
  const ignore = useMutation({ mutationFn: (id: number) => adminApi.setInboxStatus(id, 'IGNORED'), onSuccess: () => qc.invalidateQueries({ queryKey: ['inbox'] }) });

  const columns: Column<InboxRow>[] = [
    { key: 'date', header: 'Published', width: '140px', render: (i) => <span className="nowrap">{fmtDate(i.publishedAt)}</span>, sortValue: (i) => i.publishedAt },
    { key: 'feed', header: 'Feed', width: '150px', render: (i) => <span className="cell-sub">{i.feed}</span>, sortValue: (i) => i.feed },
    { key: 'title', narrow: 'title', header: 'Title', render: (i) => (i.link
        ? <a className="cell-title" href={i.link} target="_blank" rel="noopener noreferrer">{i.title}<span className="sr-only"> (opens RBI's website)</span></a>
        : <span className="cell-title">{i.title}</span>) },
    { key: 'status', header: 'Status', width: '100px', render: (i) => <Badge tone={i.status === 'NEW' ? 'blue' : 'neutral'}>{i.status.toLowerCase()}</Badge> },
    { key: 'act', header: '', width: '190px', align: 'right', render: (i) => (
      <div className="cell-actions">
        {i.status === 'NEW' && <>
          <Button size="sm" onClick={() => ignore.mutate(i.id)}>Ignore</Button>
          <LinkButton size="sm" variant="primary" icon="plus"
                      to={`/admin/documents/new?inbox=${i.id}&title=${encodeURIComponent(i.title)}${i.link ? `&link=${encodeURIComponent(i.link)}` : ''}`}>Add</LinkButton>
        </>}
      </div>) },
  ];

  return (
    <div className="stack">
    <RbiImportCard />
    <AiCard />
    <Card padded={false} title="New on RBI's feeds"
          actions={<>
            <Segmented label="Show" value={status} onChange={setStatus} options={[{ value: 'NEW', label: 'New' }, { value: 'ALL', label: 'All' }]} />
            <Button size="sm" icon="refresh" onClick={() => refresh.mutate()} disabled={refresh.isPending}>{refresh.isPending ? 'Checking' : 'Check now'}</Button>
          </>}>
      {refresh.data && <div className="banner small">{Object.entries(refresh.data).map(([k, v]) => `${k}: ${typeof v === 'number' ? `${v} new` : v}`).join(' · ')}</div>}
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : (
        <DataTable rows={q.data!} columns={columns} rowKey={(i) => String(i.id)} initialSort={{ key: 'date', dir: 'desc' }}
                   searchText={(i) => i.title} searchPlaceholder="Search the inbox"
                   emptyText="Nothing new. The feeds are checked every 6 hours, or press Check now." />
      )}
    </Card>
    </div>
  );
}
