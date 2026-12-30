import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { dueRuleOf, dueSortKey, dueText, firstPara, fmtDate, whereCited } from '../api/format';
import type { DutyFunction, DutyType, Obligation, TakesEffectEvent } from '../api/types';
import { carveOutLine, CarveOutNotice } from '../components/CarveOutNotice';
import { DueLabel } from '../components/DueLabel';
import {
  ClassifiedBy, DUTY_FUNCTIONS, DUTY_TYPES, DutyTypeBadge, FunctionChips, PenalisedThemeBadge, dutyTypeLabel, functionOptionLabel,
} from '../components/DutyBadges';
import { quoteHeading } from '../components/RbiQuote';
import { DutyFootLine, SourceTag, sourceTagText, UncheckedAiNote } from '../components/SourceTag';
import { WhoItCoversFact } from '../components/WhoItCovers';
import { Badge, Button, Card, DataTable, EmptyState, ErrorState, LinkButton, Loading, PageHeader, Segmented, SidePanel, TextButton, Toggle, type Column } from '../components/ui';
import { useDigestAvailability } from '../features/digest/useDigest';
import { ExportMenu } from '../features/export/ExportMenu';
import { RegisterFollowRow } from '../features/following/RegisterFollowRow';
import { RegisterSubnav } from '../features/register/RegisterSubnav';
import { PENDING_BEARER, bearerText, dateChips, isOthersDuty, othersDutyPending } from '../features/dutyCard/dutyCard';
import { LOOKS_WRONG } from '../features/reports/ReportError';
import { ReportForm } from '../features/reports/ReportForm';
import { DUE_FILTERS, countLine, useRegisterFilters, type DueFilter } from '../features/register/filters';
import { useScope, useScopedView } from '../features/scope/scope';
import { AllHiddenState, HiddenAiCount, HideUncheckedAiToggle, PrintedWithoutAiNote, uncheckedAiClass, useUncheckedAiFilter } from '../features/trust/uncheckedAi';
import { useDisclosure } from '../hooks/useDisclosure';
import { usePageTitle } from '../hooks/usePageTitle';

export function ObligationsPage() {
  usePageTitle('Obligations');
  const { mine } = useScope();
  const view = useScopedView();
  const [pick, setPick] = useState<Obligation>();
  const [showEvents, setShowEvents] = useState(false);
  const [searched, setSearched] = useState('');
  const all = view.data?.obligations ?? EMPTY;
  const register = useRegisterFilters(all);
  const ai = useUncheckedAiFilter(register.shown);
  const { filters, setFilter } = register;
  const gate = useDigestAvailability().data?.gate;

  // Kept stable across renders so the table doesn't re-sort ~19k rows when the panel opens or a switch moves.
  const columns = useMemo<Column<Obligation>[]>(() => [
    { key: 'source', header: 'Source', width: '170px', render: (o) => <SourceTag tag={o.sourceTag} />,
      sortValue: (o) => (o.sourceTag ? sourceTagText(o.sourceTag) : undefined) },
    { key: 'title', narrow: 'title', header: 'What to do', render: (o) => (
        <div>
          <TextButton className="cell-title" onClick={() => setPick(o)}>{o.title}</TextButton>
          <div className="cell-sub">{o.plain}</div>
          {o.penalisedTheme && <div className="row-meta cell-badges"><PenalisedThemeBadge /></div>}
          {carveOutLine(o.carveOut) && <div className="small carve-out-notice">{carveOutLine(o.carveOut)}</div>}
        </div>),
      sortValue: (o) => o.title.toLowerCase() },
    { key: 'from', header: 'From', width: '220px', narrow: 'full', render: (o) => <span className="cell-sub">{o.documentTitle}{whereCited(o.address, o.para) ? ` · ${whereCited(o.address, o.para)}` : ''}</span>,
      sortValue: (o) => o.documentTitle },
    { key: 'due', header: 'Due', width: '180px', render: (o) => <DueLabel rule={dueRuleOf(o)} />, sortValue: (o) => dueSortKey(dueRuleOf(o)) },
    { key: 'type', header: 'Duty type', width: '130px', render: (o) => <DutyTypeBadge type={o.dutyType} />,
      sortValue: (o) => (o.dutyType ? dutyTypeLabel(o.dutyType) : undefined) },
    // A duty that isn't the entity's is in the register only while that change waits for a second check: say whose it is.
    { key: 'who', header: 'Who', width: '160px', render: (o) => (isOthersDuty(o.bearer)
      ? <div className="row-meta cell-badges"><Badge tone="amber">{bearerText(o.bearer)}</Badge><FunctionChips functions={o.functions} /></div>
      : <FunctionChips functions={o.functions} emptyText />) },
  ], []);

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;
  const events = view.data!.events ?? [];
  const show = () => ai.setHide(false);
  const empty = register.active && register.shown.length === 0
    ? <EmptyState icon="check" title="No obligations match these filters" action={<TextButton onClick={register.clear}>Clear filters</TextButton>} />
    : ai.hidden > 0 && ai.shown.length === 0 ? <AllHiddenState onShow={show} /> : 'No obligations for your profile.';

  return (
    <>
      <PageHeader title="Obligations"
                  subtitle={mine ? 'What the documents that apply to you ask you to do.' : 'What the loaded documents ask regulated entities to do.'}
                  actions={<ExportMenu obligations={all} gate={gate} filtered={register.active} />} />
      <RegisterSubnav />
      <p className="note register-note">
        Shows duties from documents in force{mine ? ' for you' : ''}. Not shown: withdrawn, superseded and draft texts, and dates that only say when rules take effect.
        {events.length > 0 && <>{' '}<TextButton aria-expanded={showEvents} onClick={() => setShowEvents(!showEvents)}>
          {showEvents ? 'Hide takes-effect dates' : 'Show takes-effect dates'}</TextButton></>}
      </p>
      {showEvents && <TakesEffectDates events={events} />}
      <Card padded={false}>
        <DataTable rows={ai.shown} columns={columns} rowKey={(o) => o.code} onRowClick={setPick} className="dt-register"
                   rowClassName={uncheckedAiClass} initialSort={{ key: 'due', dir: 'asc' }}
                   searchText={obligationSearchText} searchPlaceholder="Search obligations" onSearchChange={setSearched}
                   toolbar={<>
                     <Segmented label="Due" showLabel options={DUE_FILTERS} value={filters.due ?? 'all'}
                                onChange={(v) => setFilter('due', v === 'all' ? undefined : (v as DueFilter))} />
                     <label className="inline-select">Duty type
                       <select value={filters.type ?? ''} onChange={(e) => setFilter('type', e.target.value as DutyType)}>
                         <option value="">All types</option>
                         {DUTY_TYPES.map((t) => <option key={t} value={t}>{dutyTypeLabel(t)}</option>)}
                       </select></label>
                     <label className="inline-select">Who
                       <select value={filters.who ?? ''} onChange={(e) => setFilter('who', e.target.value as DutyFunction)}>
                         <option value="">Anyone</option>
                         {DUTY_FUNCTIONS.map((f) => <option key={f} value={f}>{functionOptionLabel(f)}</option>)}
                       </select></label>
                     <Toggle checked={filters.penalised} onChange={(on) => setFilter('penalised', on ? '1' : undefined)} label="Themes RBI has penalised" />
                     {ai.unchecked > 0 && <HideUncheckedAiToggle hide={ai.hide} setHide={ai.setHide} />}
                     {register.active && <TextButton onClick={register.clear}>Clear filters</TextButton>}
                   </>}
                   notice={<>
                     <RegisterFollowRow dutyType={filters.type} who={filters.who} term={searched} />
                     <p className="small count-line" aria-live="polite">{countLine(register.shown.length, all.length)}</p>
                     {ai.unchecked > 0 && <UncheckedAiNote />}
                   </>}
                   emptyText={empty} />
        <div className="card-note"><HiddenAiCount hidden={ai.hidden} onShow={show} /><PrintedWithoutAiNote unchecked={ai.unchecked} /></div>
      </Card>
      <ObligationPanel o={pick} onClose={() => setPick(undefined)} />
    </>
  );
}

const EMPTY: Obligation[] = [];
const obligationSearchText = (o: Obligation) => `${o.title} ${o.plain ?? ''} ${o.documentTitle}`;

function ObligationPanel({ o, onClose }: { o?: Obligation; onClose: () => void }) {
  const { link } = useScope();
  const rule = o && dueRuleOf(o);
  const para = firstPara(o?.para);
  const asWritten = rule?.text && rule.text !== dueText(rule) ? rule.text : undefined;
  const doc = o && `/documents/${encodeURIComponent(o.documentCode)}`;
  const chips = o ? dateChips(o) : [];
  const report = useDisclosure();
  const { setOpen } = report;
  // Each duty starts with the form shut.
  useEffect(() => setOpen(false), [o?.code, setOpen]);
  return (
    <SidePanel open={!!o} title={o?.title ?? ''} onClose={onClose}
               actions={o && <>
                 {para && o.quote && <LinkButton to={link(`${doc}?tab=full#para-${encodeURIComponent(para)}`)} variant="primary" icon="docs">Open the paragraph</LinkButton>}
                 <LinkButton to={link(`${doc}?tab=obligations#ob-${encodeURIComponent(o.code)}`)} variant={para && o.quote ? 'secondary' : 'primary'} icon="eye">Open document</LinkButton>
                 <Button variant="danger" icon="flag" {...report.triggerProps}>{LOOKS_WRONG}</Button>
               </>}>
      {o && rule && (
        <dl className="facts">
          <dt>Source</dt><dd><SourceTag tag={o.sourceTag} /></dd>
          <dt>Due</dt><dd><DueLabel rule={rule} />{asWritten && <div className="small muted">Rule as written: {asWritten}</div>}</dd>
          {o.dutyType && <><dt>Duty type</dt><dd className="fact-line"><DutyTypeBadge type={o.dutyType} /><ClassifiedBy by={o.classifiedBy} /></dd></>}
          <dt>Who</dt><dd className="fact-line">{bearerText(o.bearer)}{o.functions?.length ? <FunctionChips functions={o.functions} /> : <span className="muted">No function named</span>}
            {othersDutyPending(o) && <div className="small muted">{PENDING_BEARER}</div>}</dd>
          {chips.length > 0 && <><dt>Dates</dt><dd><ul className="date-chips" aria-label="Dates">{chips.map((c) => <li key={c.key}>{c.text}</li>)}</ul></dd></>}
          {o.penalisedTheme && <><dt>Penalties</dt><dd className="fact-line">
            <PenalisedThemeBadge /><Link to={link(`${doc}?tab=penalties`)}>See penalties on this document</Link></dd></>}
          <dt>From</dt><dd>{o.documentTitle}{whereCited(o.address, o.para) ? `, ${whereCited(o.address, o.para)}` : ''}</dd>
          {(o.applicabilityFrom || o.carveOut) && <><dt>Who it covers</dt><dd>
            {o.applicabilityFrom && <WhoItCoversFact from={o.applicabilityFrom} documentLink={link(doc!)} />}
            <CarveOutNotice carveOut={o.carveOut} /></dd></>}
          {o.plain && <><dt>In plain words</dt><dd>{o.plain}</dd></>}
          {o.quote && <><dt>{quoteHeading(o.para, o.address)}</dt><dd><blockquote>{o.quote}</blockquote></dd></>}
          {o.steps.length > 0 && <><dt>Steps</dt><dd><ol>{o.steps.map((s) => <li key={s}>{s}</li>)}</ol></dd></>}
        </dl>
      )}
      {o && <DutyFootLine />}
      {o && report.open && <ReportForm id={report.panelId} obligation={o} onCancel={() => report.close()} />}
    </SidePanel>
  );
}

const eventWhat = (e: TakesEffectEvent) => (e.obligationCode ? e.title : 'Takes effect');

/** Dates when rules take effect: kept out of the register, listed here on request. */
function TakesEffectDates({ events }: { events: TakesEffectEvent[] }) {
  const { link } = useScope();
  const columns: Column<TakesEffectEvent>[] = [
    { key: 'on', header: 'Date', width: '140px', render: (e) => <span className="nowrap">{e.on ? fmtDate(e.on) : 'Date not given'}</span>, sortValue: (e) => e.on },
    { key: 'doc', header: 'Document', narrow: 'title', render: (e) => <Link className="cell-title" to={link(`/documents/${encodeURIComponent(e.documentCode)}`)}>{e.documentTitle}</Link>,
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
