import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { dueRuleOf, dueSortKey, dueText, firstPara, fmtDate, PRIORITY_ORDER } from '../api/format';
import type { Obligation, TakesEffectEvent } from '../api/types';
import { DueLabel } from '../components/DueLabel';
import { quoteHeading } from '../components/RbiQuote';
import { SourceTag, sourceTagText, UncheckedAiNote } from '../components/SourceTag';
import { Badge, Card, DataTable, ErrorState, LinkButton, Loading, PageHeader, SidePanel, TextButton, priorityTone, type Column } from '../components/ui';
import { useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';
import { AllHiddenState, HiddenAiCount, HideUncheckedAiToggle, PrintedWithoutAiNote, uncheckedAiClass, useUncheckedAiFilter } from '../features/trust/uncheckedAi';

export function ObligationsPage() {
  const { profile } = useProfile();
  const view = useView();
  const [pick, setPick] = useState<Obligation>();
  const [showEvents, setShowEvents] = useState(false);
  const ai = useUncheckedAiFilter(view.data?.obligations ?? []);

  // Kept stable across renders so the table doesn't re-sort ~19k rows when the panel opens or the switch moves.
  const columns = useMemo<Column<Obligation>[]>(() => [
    { key: 'source', header: 'Source', width: '170px', render: (o) => <SourceTag tag={o.sourceTag} />,
      sortValue: (o) => (o.sourceTag ? sourceTagText(o.sourceTag) : undefined) },
    { key: 'title', narrow: 'title', header: 'What to do', render: (o) => (
        <div><TextButton className="cell-title" onClick={() => setPick(o)}>{o.title}</TextButton><div className="cell-sub">{o.plain}</div></div>),
      sortValue: (o) => o.title.toLowerCase() },
    { key: 'from', header: 'From', width: '240px', narrow: 'full', render: (o) => <span className="cell-sub">{o.documentTitle}{o.para ? ` · para ${o.para}` : ''}</span>,
      sortValue: (o) => o.documentTitle },
    { key: 'due', header: 'Due', width: '190px', render: (o) => <DueLabel rule={dueRuleOf(o)} />, sortValue: (o) => dueSortKey(dueRuleOf(o)) },
    { key: 'prio', header: 'Priority', width: '110px', render: (o) => <Badge tone={priorityTone(o.priority)}>{o.priority}</Badge>,
      sortValue: (o) => PRIORITY_ORDER[o.priority] ?? 9 },
  ], []);

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;
  const events = view.data!.events ?? [];
  const show = () => ai.setHide(false);

  return (
    <>
      <PageHeader title="Obligations"
                  subtitle={profile?.entityType ? 'What the documents that apply to you ask you to do.' : 'What the loaded documents ask regulated entities to do. Choose your entity type to narrow this down.'} />
      <p className="note register-note">
        Shows duties from documents in force for you. Not shown: withdrawn, superseded and draft texts, and dates that only say when rules take effect.
        {events.length > 0 && <>{' '}<TextButton aria-expanded={showEvents} onClick={() => setShowEvents(!showEvents)}>
          {showEvents ? 'Hide takes-effect dates' : 'Show takes-effect dates'}</TextButton></>}
      </p>
      {showEvents && <TakesEffectDates events={events} />}
      <Card padded={false}>
        <DataTable rows={ai.shown} columns={columns} rowKey={(o) => o.code} onRowClick={setPick} className="dt-register"
                   rowClassName={uncheckedAiClass} initialSort={{ key: 'due', dir: 'asc' }}
                   searchText={obligationSearchText} searchPlaceholder="Search obligations"
                   toolbar={ai.unchecked > 0 && <HideUncheckedAiToggle hide={ai.hide} setHide={ai.setHide} />}
                   notice={ai.unchecked > 0 && <UncheckedAiNote />}
                   emptyText={ai.hidden > 0 && ai.shown.length === 0 ? <AllHiddenState onShow={show} /> : 'No obligations for your profile.'} />
        <div className="card-note"><HiddenAiCount hidden={ai.hidden} onShow={show} /><PrintedWithoutAiNote unchecked={ai.unchecked} /></div>
      </Card>
      <ObligationPanel o={pick} onClose={() => setPick(undefined)} />
    </>
  );
}

const obligationSearchText = (o: Obligation) => `${o.title} ${o.plain ?? ''} ${o.documentTitle}`;

function ObligationPanel({ o, onClose }: { o?: Obligation; onClose: () => void }) {
  const rule = o && dueRuleOf(o);
  const para = firstPara(o?.para);
  const asWritten = rule?.text && rule.text !== dueText(rule) ? rule.text : undefined;
  return (
    <SidePanel open={!!o} title={o?.title ?? ''} onClose={onClose}
               actions={o && <>
                 {para && o.quote && <LinkButton to={`/documents/${o.documentCode}?tab=full#para-${encodeURIComponent(para)}`} variant="primary" icon="docs">Open the paragraph</LinkButton>}
                 <LinkButton to={`/documents/${o.documentCode}?tab=obligations#ob-${encodeURIComponent(o.code)}`} variant={para && o.quote ? 'secondary' : 'primary'} icon="eye">Open document</LinkButton>
               </>}>
      {o && rule && (
        <dl className="facts">
          <dt>Source</dt><dd><SourceTag tag={o.sourceTag} /></dd>
          <dt>Due</dt><dd><DueLabel rule={rule} />{asWritten && <div className="small muted">Rule as written: {asWritten}</div>}</dd>
          <dt>From</dt><dd>{o.documentTitle}{o.para ? `, paragraph ${o.para}` : ''}</dd>
          {o.plain && <><dt>In plain words</dt><dd>{o.plain}</dd></>}
          {o.quote && <><dt>{quoteHeading(o.para)}</dt><dd><blockquote>{o.quote}</blockquote></dd></>}
          {o.steps.length > 0 && <><dt>Steps</dt><dd><ol>{o.steps.map((s) => <li key={s}>{s}</li>)}</ol></dd></>}
          <dt>Priority</dt><dd><Badge tone={priorityTone(o.priority)}>{o.priority}</Badge></dd>
        </dl>
      )}
    </SidePanel>
  );
}

const eventWhat = (e: TakesEffectEvent) => (e.obligationCode ? e.title : 'Takes effect');

/** Dates when rules take effect: kept out of the register, listed here on request. */
function TakesEffectDates({ events }: { events: TakesEffectEvent[] }) {
  const columns: Column<TakesEffectEvent>[] = [
    { key: 'on', header: 'Date', width: '140px', render: (e) => <span className="nowrap">{e.on ? fmtDate(e.on) : 'Date not given'}</span>, sortValue: (e) => e.on },
    { key: 'doc', header: 'Document', narrow: 'title', render: (e) => <Link className="cell-title" to={`/documents/${e.documentCode}`}>{e.documentTitle}</Link>,
      sortValue: (e) => e.documentTitle },
    { key: 'what', header: 'What takes effect', narrow: 'full', render: (e) => <span className="cell-sub">{eventWhat(e)}</span> },
  ];
  return (
    <Card title="Takes-effect dates" padded={false}>
      <DataTable rows={events} columns={columns} rowKey={(e) => `${e.documentCode}-${e.obligationCode ?? 'doc'}`} pageSize={5}
                 initialSort={{ key: 'on', dir: 'asc' }} caption="Dates when rules take effect" />
    </Card>
  );
}
