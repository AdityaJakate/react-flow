import { useEffect } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { ApiError, api } from '../api/client';
import { fmtDate, lakh, whereCitedTitle } from '../api/format';
import type { DocumentDetail, Obligation, PenaltyNote } from '../api/types';
import { AppliesBadge, READER_TABS, RbiButton, TypeBadge } from '../components/DocBits';
import { MatchCallout } from '../components/AppliesBadge';
import { CarveOutNotice } from '../components/CarveOutNotice';
import { CompareTable } from '../components/CompareTable';
import { ClassifiedBy, DutyTypeBadge, FunctionChips, PenalisedThemeBadge } from '../components/DutyBadges';
import { readOnText } from '../components/IndependenceLine';
import { NotInRegisterBanner } from '../components/NotInRegisterBanner';
import { RbiQuote } from '../components/RbiQuote';
import { RegisterChanges } from '../components/RegisterChanges';
import { DutyFootLine, SourceTag, UncheckedAiNote, summarySource } from '../components/SourceTag';
import { StatusBadge, statusNoteShown } from '../components/StatusBadge';
import { SupersessionTrail } from '../components/SupersessionTrail';
import { WhoItCoversLine } from '../components/WhoItCovers';
import { Badge, Card, EmptyState, ErrorState, Icon, LinkButton, Loading, TabPanel, Tabs, TextButton, useAnnounce } from '../components/ui';
import { countClick } from '../features/activity/activity';
import { DutyFacts } from '../features/dutyCard/DutyFacts';
import { FollowButton } from '../features/following/FollowButton';
import { useProfile } from '../features/profile/profile';
import { AsOnAmendments, AsOnBanner } from '../features/reader/AsOnBanner';
import { AsOnControl } from '../features/reader/AsOnControl';
import { TODAY_ONLY_LINE, asOnTitle, nextChangeOn, quickDates, workingOutText } from '../features/reader/asOn';
import { useAsOn } from '../features/reader/useAsOn';
import { FullText } from '../features/reader/FullText';
import { LinkedDocuments } from '../features/reader/LinkedDocuments';
import { PARA_PREFIX } from '../features/reader/reader';
import { ReportErrorToggle } from '../features/reports/ReportError';
import { useScope } from '../features/scope/scope';
import { SuccessorLine } from '../features/successors/SuccessorLine';
import { AllHiddenState, HiddenAiCount, HideUncheckedAiToggle, PrintedWithoutAiNote, uncheckedAiClass, useUncheckedAiFilter } from '../features/trust/uncheckedAi';
import { shortenTitle, usePageTitle } from '../hooks/usePageTitle';
import { useHashTarget } from '../hooks/useScrollToHash';
import { patchParams } from '../hooks/useUrlState';

type Tab = keyof typeof READER_TABS;

const isParagraphHash = (id: string) => id.startsWith(PARA_PREFIX);

/** The tab the address asks for, or the full text when it names none, an unknown one, or Compare without a comparison. */
function tabShown(asked: string | null, d?: DocumentDetail): Tab {
  if (!asked || !(asked in READER_TABS)) return 'full';
  if (asked === 'compare' && d && !d.comparison) return 'full';
  return asked as Tab;
}

export function ReaderPage() {
  const { code = '' } = useParams();
  const { profile } = useProfile();
  const { link } = useScope();
  const [params, setParams] = useSearchParams();
  const { asOn, setAsOn } = useAsOn();
  const announce = useAnnounce();
  // While another date is worked out, the old text stays on the page.
  const q = useQuery({ queryKey: ['doc', code, profile, asOn], queryFn: () => api.document(code, profile, asOn), placeholderData: keepPreviousData });
  const tab = tabShown(params.get('tab'), q.data);
  const busy = q.isPlaceholderData && q.isFetching;
  const dated = q.data?.asOn && !q.data.asOn.isToday ? q.data.asOn : undefined;
  const shownDate = !q.isPlaceholderData ? dated?.date : undefined;
  useEffect(() => { if (shownDate) announce(`${asOnTitle(shownDate)}.`); }, [shownDate, announce]);

  const loadedCode = q.data?.document.code;
  useEffect(() => { if (loadedCode) countClick('OPEN_DOCUMENT', loadedCode); }, [loadedCode]);
  // Paragraph links are the full text's own job: it opens the chapter first.
  useHashTarget(isParagraphHash, tab, loadedCode);
  usePageTitle(q.data ? shortenTitle(q.data.document.shortTitle ?? q.data.document.title)
    : q.error instanceof ApiError && q.error.status === 404 ? 'Not found' : undefined);

  if (q.isLoading) return <Loading />;
  if (q.error) return <>
    <ErrorState error={q.error} />
    {asOn && <p className="state-action"><TextButton onClick={() => setAsOn(undefined)}>Back to today</TextButton></p>}
  </>;
  const d = q.data!;
  const doc = d.document;

  const tabs = [
    { id: 'full', label: READER_TABS.full, icon: 'docs' as const },
    { id: 'summary', label: READER_TABS.summary, icon: 'sparkle' as const },
    { id: 'obligations', label: READER_TABS.obligations, icon: 'check' as const, count: d.obligations.length },
    { id: 'penalties', label: READER_TABS.penalties, icon: 'scale' as const, count: d.penalties.length + (d.penaltyNotes?.length ?? 0) },
    { id: 'linked', label: READER_TABS.linked, icon: 'link' as const, count: d.links.length },
    ...(d.comparison ? [{ id: 'compare', label: READER_TABS.compare, icon: 'diff' as const }] : []),
  ];

  return (
    <>
      <div className="reader-head">
        <LinkButton to={link('/documents')} size="sm" variant="ghost" icon="chevronLeft">Documents</LinkButton>
        <div className="reader-title">
          <div className="row-meta"><TypeBadge type={doc.type} /><StatusBadge status={doc.status} statusKind={doc.statusKind} />
            <span>Issued {fmtDate(doc.issuedOn)}</span>{profile?.entityType && <AppliesBadge doc={doc} />}</div>
          <h1>{doc.title}</h1>
          <SupersessionTrail doc={doc} />
          {doc.refNo && <p className="page-sub">{doc.refNo}</p>}
          {statusNoteShown(doc) && <p className="small muted">Status note: {statusNoteShown(doc)}</p>}
        </div>
        <div className="reader-side">
          <div className="page-actions">
            <FollowButton kind="doc" value={doc.code} label={doc.shortTitle ?? doc.title} name={shortenTitle(doc.shortTitle ?? doc.title)} />
            <LinkButton to={`/documents/${encodeURIComponent(doc.code)}/impact`} size="sm" icon="list">Impact note</LinkButton>
            <RbiButton url={doc.sourceUrl} code={doc.code} label="Open on RBI's website" />
          </div>
          {d.textReadOn && <p className="small muted read-on">{readOnText(d.textReadOn)}</p>}
          <AsOnControl value={asOn} onChange={setAsOn} quick={quickDates(new Date(), nextChangeOn(d.links))} />
        </div>
      </div>
      {busy && asOn && <p className="small muted" role="status">{workingOutText(asOn)}</p>}
      {dated && <>
        <AsOnBanner asOn={dated} doc={doc} onToday={() => setAsOn(undefined)} />
        <AsOnAmendments asOn={dated} />
      </>}
      {profile?.entityType && <MatchCallout doc={doc} />}
      <Tabs id="reader" label="Parts of this document" items={tabs} active={tab}
            onChange={(t) => { setParams((p) => patchParams(p, { tab: t }), { replace: true }); countClick('OPEN_TAB', doc.code, t); }} />
      <TabPanel tabsId="reader" active={tab} busy={busy}>
        {/* Keyed by document: another document from the cache starts with its own chapters open. */}
        {tab === 'full' && <FullText key={doc.code} d={d} />}
        {tab === 'summary' && <Summary d={d} />}
        {dated && (tab === 'obligations' || tab === 'penalties') && <p className="small muted">{TODAY_ONLY_LINE}</p>}
        {tab === 'obligations' && <Obligations d={d} />}
        {tab === 'penalties' && <Penalties d={d} />}
        {tab === 'linked' && <LinkedDocuments links={d.links} />}
        {tab === 'compare' && <Compare d={d} />}
      </TabPanel>
    </>
  );
}

function Summary({ d }: { d: DocumentDetail }) {
  const source = summarySource(d.summaryKind);
  return (
    <div className="split">
      <div className="stack">
        <Card title={<>In short {source && <SourceTag tag={{ kind: source.tag }} />}</>}>
          {d.summary.length === 0 ? <p className="muted">No summary yet. It is added once RBI's text has been read.</p>
            : <ul className="bullets">{d.summary.map((s) => <li key={s}>{s}</li>)}</ul>}
          {d.whatChanged && <><h3 className="sub">What it changes</h3><p>{d.whatChanged}</p></>}
          <p className="muted small">{source?.line ?? 'A plain-language summary of the text on RBI\'s page.'}</p>
        </Card>
        <RegisterChanges changes={d.changes ?? []} />
      </div>
      <Card title="What to check">
        {d.todos.length === 0 ? <p className="muted">Nothing to check.</p> : <ul className="checklist">{d.todos.map((t) => <li key={t}><Icon name="check" size={14} />{t}</li>)}</ul>}
        <h3 className="sub">Versions</h3>
        <ul className="rows compact">
          {d.versions.map((v) => (
            <li key={v.label + v.dated} className="row"><div className="row-main"><div className="row-title">{v.label} · {v.dated} {v.current && <Badge tone="green">Current</Badge>}</div>
              {v.note && <div className="row-line">{v.note}</div>}</div></li>
          ))}
        </ul>
      </Card>
    </div>
  );
}

function Obligations({ d }: { d: DocumentDetail }) {
  const ai = useUncheckedAiFilter(d.obligations);
  const retired = d.retiredObligations ?? [];
  if (d.obligations.length === 0 && retired.length === 0) return <EmptyState icon="check" title="No obligations listed for this document" />;
  if (d.obligations.length === 0) return <RetiredDuties duties={retired} />;
  const show = () => ai.setHide(false);
  return (
    <div className="stack">
      <NotInRegisterBanner doc={d.document} />
      <div className="list-bar">
        <span className="muted">{d.obligations.length === 1 ? '1 obligation' : `${d.obligations.length} obligations`}</span>
        {ai.unchecked > 0 && <HideUncheckedAiToggle hide={ai.hide} setHide={ai.setHide} />}
      </div>
      {ai.unchecked > 0 && <UncheckedAiNote />}
      {ai.shown.length === 0 ? <AllHiddenState onShow={show} /> : ai.shown.map((o) => <ObligationCard key={o.code} o={o} issuedOn={d.document.issuedOn} />)}
      <HiddenAiCount hidden={ai.hidden} onShow={show} />
      <PrintedWithoutAiNote unchecked={ai.unchecked} />
      {retired.length > 0 && <RetiredDuties duties={retired} />}
    </div>
  );
}

/** Duties retired because an amendment deleted their paragraph (phase 3), newest first, with where each went. */
function RetiredDuties({ duties }: { duties: Obligation[] }) {
  return (
    <Card title="No longer apply, and where they went">
      <ul className="rows compact" aria-label="Duties that no longer apply">
        {duties.map((o) => (
          <li key={o.code} className="row" id={`ob-${o.code}`}>
            <div className="row-main">
              <div className="row-title">{o.title}</div>
              <div className="row-meta">
                {whereCitedTitle(o.address, o.para) && <span>{whereCitedTitle(o.address, o.para)}</span>}
                {o.retiredAt && <span>No longer applies from {fmtDate(o.retiredAt.slice(0, 10))}</span>}
              </div>
              <SuccessorLine successor={o.successor} />
            </div>
          </li>
        ))}
      </ul>
    </Card>
  );
}

/** The reader's duty card: where it came from, Who / By when / Unless or provided that, the three dates, RBI's words, and Looks wrong. */
function ObligationCard({ o, issuedOn }: { o: Obligation; issuedOn?: string }) {
  return (
    <Card id={`ob-${o.code}`} className={uncheckedAiClass(o)} title={o.title}>
      {o.successor && <div className="callout successor-callout"><SuccessorLine successor={o.successor} /></div>}
      <div className="row-meta ob-meta">
        <SourceTag tag={o.sourceTag} />
        <DutyTypeBadge type={o.dutyType} />
        <FunctionChips functions={o.functions} />
        {whereCitedTitle(o.address, o.para) && <span>{whereCitedTitle(o.address, o.para)}</span>}
        <PenalisedThemeBadge show={!!o.penalisedTheme} />
      </div>
      {o.dutyType && <p className="ob-sorted"><ClassifiedBy by={o.classifiedBy} /></p>}
      <DutyFacts o={o} documentIssuedOn={issuedOn} />
      <WhoItCoversLine from={o.applicabilityFrom} />
      <CarveOutNotice carveOut={o.carveOut} />
      {o.plain && <p>{o.plain}</p>}
      <RbiQuote quote={o.quote} para={o.para} address={o.address} verified={o.quoteTag === 'RBI_TEXT'} terms={o.terms} />
      {o.steps.length > 0 && <ol>{o.steps.map((s) => <li key={s}>{s}</li>)}</ol>}
      <div className="duty-card-foot">
        <DutyFootLine />
        <ReportErrorToggle obligation={o} />
      </div>
    </Card>
  );
}

/** The text's AI notes, as bullets citing their paragraphs. */
function NoteList({ notes }: { notes: PenaltyNote[] }) {
  return <ul className="bullets">{notes.map((n) => <li key={n.text}>{n.text} <span className="muted">(para {n.paras.join(', ')})</span></li>)}</ul>;
}

function Penalties({ d }: { d: DocumentDetail }) {
  const notes = d.penaltyNotes ?? [];
  // A note on the section the Directions are made under says what the text says, not what RBI fines under.
  const powers = notes.filter((n) => n.kind === 'direction_power');
  const consequences = notes.filter((n) => n.kind !== 'direction_power');
  if (d.penalties.length === 0 && notes.length === 0) return <EmptyState icon="scale" title={d.aiModel
    ? "RBI's text doesn't say what happens if an entity doesn't comply, and no RBI penalties are linked to it"
    : 'No RBI penalties linked to this document'} />;
  return (
    <div className="stack">
      {consequences.length > 0 && (
        <Card title={<>What the text says about non-compliance <SourceTag tag={{ kind: 'AI_UNCHECKED' }} /></>}>
          <NoteList notes={consequences} />
          <UncheckedAiNote />
        </Card>
      )}
      {powers.length > 0 && (
        <Card title={<>What the text says <SourceTag tag={{ kind: 'AI_UNCHECKED' }} /></>}>
          <NoteList notes={powers} />
          <p className="muted small">The sections these Directions are made under. They are not the section RBI fines under.</p>
          <UncheckedAiNote />
        </Card>
      )}
      {d.penalties.length > 0 && notes.length > 0 && <h3 className="sub">Penalties RBI has imposed</h3>}
      {d.penalties.map((p) => (
        <Card key={p.code} title={`${p.entityName}: ${lakh(p.amountLakh)}`}
              actions={<>{p.pressUrl && <LinkButton to={p.pressUrl} size="sm" icon="external">Press release</LinkButton>}</>}>
          <p className="muted">Order of {fmtDate(p.orderDate)}{p.para ? `, under paragraph ${p.para}` : ''}</p>
          <p>{p.finding}</p>
          {p.steps.length > 0 && <><h3 className="sub">How to avoid it</h3><ol>{p.steps.map((s) => <li key={s}>{s}</li>)}</ol></>}
        </Card>
      ))}
    </div>
  );
}

function Compare({ d }: { d: DocumentDetail }) {
  // The tab is only offered when there is a comparison.
  const c = d.comparison;
  if (!c) return null;
  return (
    <Card title={c.line ?? 'Compare versions'} padded={false}>
      <CompareTable oldLabel={c.oldLabel} newLabel={c.newLabel} rows={c.rows} />
    </Card>
  );
}
