import { useEffect, useState } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { dueRuleOf, fmtDate, lakh } from '../api/format';
import type { DocumentDetail, Link as DocLink, Obligation } from '../api/types';
import { AppliesBadge, READER_TABS, RbiButton, TypeBadge, ViewButton } from '../components/DocBits';
import { DueLabel } from '../components/DueLabel';
import { NotInRegisterBanner } from '../components/NotInRegisterBanner';
import { RbiQuote } from '../components/RbiQuote';
import { RegisterChanges } from '../components/RegisterChanges';
import { SourceTag, UncheckedAiNote } from '../components/SourceTag';
import { StatusBadge, statusNoteShown } from '../components/StatusBadge';
import { SupersessionTrail } from '../components/SupersessionTrail';
import { Badge, Card, Collapse, EmptyState, ErrorState, Icon, LinkButton, Loading, Segmented, TabPanel, Tabs, priorityTone } from '../components/ui';
import { countClick } from '../features/activity/activity';
import { useProfile } from '../features/profile/profile';
import { AllHiddenState, HiddenAiCount, HideUncheckedAiToggle, PrintedWithoutAiNote, uncheckedAiClass, useUncheckedAiFilter } from '../features/trust/uncheckedAi';
import { useScrollToHash } from '../hooks/useScrollToHash';

type Tab = keyof typeof READER_TABS;

export function ReaderPage() {
  const { code = '' } = useParams();
  const { profile } = useProfile();
  const [params, setParams] = useSearchParams();
  const tab = (params.get('tab') as Tab) || 'full';
  const q = useQuery({ queryKey: ['doc', code, profile], queryFn: () => api.document(code, profile) });

  const loadedCode = q.data?.document.code;
  useEffect(() => { if (loadedCode) countClick('OPEN_DOCUMENT', loadedCode); }, [loadedCode]);
  useScrollToHash(tab, loadedCode);

  if (q.isLoading) return <Loading />;
  if (q.error) return <ErrorState error={q.error} />;
  const d = q.data!;
  const doc = d.document;

  const tabs = [
    { id: 'full', label: READER_TABS.full, icon: 'docs' as const },
    { id: 'summary', label: READER_TABS.summary, icon: 'sparkle' as const },
    { id: 'obligations', label: READER_TABS.obligations, icon: 'check' as const, count: d.obligations.length },
    { id: 'penalties', label: READER_TABS.penalties, icon: 'scale' as const, count: d.penalties.length + (d.penaltyNotes?.length ?? 0) },
    { id: 'linked', label: READER_TABS.linked, icon: 'link' as const, count: d.links.length },
    { id: 'compare', label: READER_TABS.compare, icon: 'diff' as const },
  ];

  return (
    <>
      <div className="reader-head">
        <LinkButton to="/documents" size="sm" variant="ghost" icon="chevronLeft">Documents</LinkButton>
        <div className="reader-title">
          <div className="row-meta"><TypeBadge type={doc.type} /><StatusBadge status={doc.status} statusKind={doc.statusKind} />
            <span>Issued {fmtDate(doc.issuedOn)}</span>{profile?.entityType && <AppliesBadge doc={doc} />}</div>
          <h1>{doc.title}</h1>
          <SupersessionTrail doc={doc} />
          {doc.refNo && <p className="page-sub">{doc.refNo}</p>}
          {statusNoteShown(doc) && <p className="small muted">Status note: {statusNoteShown(doc)}</p>}
        </div>
        <div className="page-actions"><RbiButton url={doc.sourceUrl} code={doc.code} label="Open on RBI's website" /></div>
      </div>
      {profile?.entityType && doc.reason && (
        <div className={`callout ${doc.applies ? 'callout-blue' : ''}`}><strong className="callout-title">{doc.applies ? 'Why it applies to you' : 'Why it doesn\'t apply to you'}</strong>{doc.reason}</div>
      )}
      <Tabs id="reader" label="Parts of this document" items={tabs} active={tab}
            onChange={(t) => { setParams({ tab: t }, { replace: true }); countClick('OPEN_TAB', doc.code, t); }} />
      <TabPanel tabsId="reader" active={tab}>
        {tab === 'full' && <FullText d={d} />}
        {tab === 'summary' && <Summary d={d} />}
        {tab === 'obligations' && <Obligations d={d} />}
        {tab === 'penalties' && <Penalties d={d} />}
        {tab === 'linked' && <Linked d={d} />}
        {tab === 'compare' && <Compare d={d} />}
      </TabPanel>
    </>
  );
}

function FullText({ d }: { d: DocumentDetail }) {
  if (d.chapters.length === 0) return (
    <Card>
      {d.preamble && <p>{d.preamble}</p>}
      <EmptyState title="Paragraphs aren't loaded for this document" action={<RbiButton url={d.document.sourceUrl} code={d.document.code} label="Read it on RBI's website" />}>
        The summary and links are here; the full text is on RBI's page.
      </EmptyState>
    </Card>
  );
  return (
    <div className="chapters">
      {d.preamble && <p className="muted">{d.preamble}</p>}
      {d.chapters.map((c) => (
        <Collapse key={c.code} title={c.name} count={c.paragraphs.length} actions={c.ruleLabel && <Badge>{c.ruleLabel}</Badge>}>
          <div>
            {c.paragraphs.map((p, i) => (
              <article key={`${p.no}-${i}`} className="para" id={p.no ? `para-${p.no}` : undefined} tabIndex={p.no ? -1 : undefined}>
                <header><span className="para-no">{p.no}</span><h3>{p.heading}</h3>{p.changeLabel && <Badge tone="purple">{p.changeLabel}</Badge>}</header>
                {p.text && p.text.split('\n\n').map((t, j) => <p key={j} className="para-text">{t}</p>)}
                {p.plain && <p><strong>In plain words: </strong>{p.plain}</p>}
                {p.note && <p className="para-note"><Icon name="sparkle" size={14} /> {p.note}</p>}
                {(p.history?.length ?? 0) > 0 && (
                  <ul className="history">{p.history!.map((h, i) => <li key={i}><span>{h.when}</span>{h.what}</li>)}</ul>
                )}
              </article>
            ))}
          </div>
        </Collapse>
      ))}
    </div>
  );
}

const SUMMARY_SOURCE: Record<string, { tag: 'AI_UNCHECKED' | 'RBI_TEXT'; line: string }> = {
  ai: { tag: 'AI_UNCHECKED', line: "Written by AI from RBI's text, in plain words, and not yet checked by a person. Check the full text before you rely on it." },
  extract: { tag: 'RBI_TEXT', line: "RBI's own sentences, picked from the text." },
};

function Summary({ d }: { d: DocumentDetail }) {
  const source = d.summaryKind ? SUMMARY_SOURCE[d.summaryKind] : undefined;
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
  if (d.obligations.length === 0) return <EmptyState icon="check" title="No obligations listed for this document" />;
  const show = () => ai.setHide(false);
  return (
    <div className="stack">
      <NotInRegisterBanner doc={d.document} />
      <div className="list-bar">
        <span className="muted">{d.obligations.length === 1 ? '1 obligation' : `${d.obligations.length} obligations`}</span>
        {ai.unchecked > 0 && <HideUncheckedAiToggle hide={ai.hide} setHide={ai.setHide} />}
      </div>
      {ai.unchecked > 0 && <UncheckedAiNote />}
      {ai.shown.length === 0 ? <AllHiddenState onShow={show} /> : ai.shown.map((o) => <ObligationCard key={o.code} o={o} />)}
      <HiddenAiCount hidden={ai.hidden} onShow={show} />
      <PrintedWithoutAiNote unchecked={ai.unchecked} />
    </div>
  );
}

function ObligationCard({ o }: { o: Obligation }) {
  return (
    <Card id={`ob-${o.code}`} className={uncheckedAiClass(o)} title={<><Badge tone={priorityTone(o.priority)}>{o.priority}</Badge> {o.title}</>}>
      <div className="row-meta ob-meta">
        <SourceTag tag={o.sourceTag} />
        <DueLabel rule={dueRuleOf(o)} />
        {o.para && <span>Para {o.para}</span>}
      </div>
      {o.plain && <p>{o.plain}</p>}
      <RbiQuote quote={o.quote} para={o.para} verified={o.quoteTag === 'RBI_TEXT'} />
      {o.steps.length > 0 && <ol>{o.steps.map((s) => <li key={s}>{s}</li>)}</ol>}
    </Card>
  );
}

function Penalties({ d }: { d: DocumentDetail }) {
  const notes = d.penaltyNotes ?? [];
  if (d.penalties.length === 0 && notes.length === 0) return <EmptyState icon="scale" title={d.aiModel
    ? "RBI's text doesn't say what happens if an entity doesn't comply, and no RBI penalties are linked to it"
    : 'No RBI penalties linked to this document'} />;
  return (
    <div className="stack">
      {notes.length > 0 && (
        <Card title={<>What the text says about non-compliance <SourceTag tag={{ kind: 'AI_UNCHECKED' }} /></>}>
          <ul className="bullets">{notes.map((n) => <li key={n.text}>{n.text} <span className="muted">(para {n.paras.join(', ')})</span></li>)}</ul>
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

function Linked({ d }: { d: DocumentDetail }) {
  const [mode, setMode] = useState<'list' | 'diagram'>('list');
  if (d.links.length === 0) return <EmptyState icon="link" title="No linked documents" />;
  return (
    <Card title="Linked documents" actions={<Segmented label="View" value={mode} onChange={setMode}
            options={[{ value: 'list', label: 'List' }, { value: 'diagram', label: 'Diagram' }]} />}>
      {mode === 'list' ? (
        <ul className="rows">
          {d.links.map((l) => (
            <li key={l.relation + l.code} className="row">
              <div className="row-main"><div className="row-meta"><Badge tone="blue">{l.relation}</Badge><TypeBadge type={l.type} />
                {l.statusKind && <StatusBadge status={l.status} statusKind={l.statusKind} />}<span>{fmtDate(l.issuedOn)}</span></div>
                <div className="row-title">{l.title}</div></div>
              <div className="row-actions"><ViewButton code={l.code} /></div>
            </li>
          ))}
        </ul>
      ) : <LinkDiagram center={d.document.shortTitle ?? d.document.title} links={d.links} />}
    </Card>
  );
}

/** Splits a title into at most two lines of about n characters, ending in … when it is longer. */
function twoLines(s: string, n: number): string[] {
  if (s.length <= n) return [s];
  const cut = s.lastIndexOf(' ', n);
  const first = s.slice(0, cut > 0 ? cut : n);
  const rest = s.slice(first.length).trim();
  return [first, rest.length > n ? rest.slice(0, n - 1) + '…' : rest];
}

function DiagramBox({ x, y, width, type, title, center }: { x: number; y: number; width: number; type: string; title: string; center?: boolean }) {
  return (
    <>
      <title>{title}</title>
      <rect x={x} y={y} width={width} height={BOX_H} rx={10} className={`diagram-node ${center ? 'is-center' : ''}`} />
      <text x={x + 14} y={y + 21} className="diagram-type">{type}</text>
      {twoLines(title, Math.floor((width - 28) / 7.4)).map((t, i) => <text key={i} x={x + 14} y={y + 40 + i * 17} className="diagram-label">{t}</text>)}
    </>
  );
}

const BOX_H = 68;

export function LinkDiagram({ center, links }: { center: string; links: DocLink[] }) {
  // On a phone the links hang below the document, because side by side the text would be too small to read.
  const narrow = window.matchMedia?.('(max-width: 760px)').matches ?? false;
  const w = narrow ? 326 : 920, rowH = narrow ? 104 : 88;
  const boxX = narrow ? 24 : 500, boxW = w - boxX - 1;
  const h = narrow ? BOX_H + links.length * rowH + 1 : Math.max(120, links.length * rowH);
  const centerY = narrow ? 1 : (h - BOX_H) / 2;
  return (
    <svg className="diagram" viewBox={`0 0 ${w} ${h}`} role="group" aria-label="Diagram of linked documents">
      {links.map((l, i) => {
        const y = narrow ? BOX_H + i * rowH + 35 : (h - links.length * rowH) / 2 + i * rowH + 10;
        const mid = y + BOX_H / 2, from = centerY + BOX_H / 2;
        return (
          <g key={l.relation + l.code}>
            <path d={narrow ? `M10 ${BOX_H} V ${mid} H ${boxX}` : `M320 ${from} C 410 ${from}, 410 ${mid}, ${boxX} ${mid}`} className="diagram-edge" />
            <text x={narrow ? boxX : 410} y={narrow ? y - 9 : (from + mid) / 2 + 4} className="diagram-rel" textAnchor={narrow ? 'start' : 'middle'}>{l.relation}</text>
            <a href={`/documents/${l.code}`}><DiagramBox x={boxX} y={y} width={boxW} type={l.type} title={l.title} /></a>
          </g>
        );
      })}
      <g><DiagramBox x={1} y={centerY} width={narrow ? w - 2 : 319} type="This document" title={center} center /></g>
    </svg>
  );
}

function Compare({ d }: { d: DocumentDetail }) {
  const c = d.comparison;
  if (!c) return (
    <Card><EmptyState icon="diff" title="No earlier version to compare">
      {d.versions.length > 1 ? 'Versions are listed in the Summary tab.' : 'This document has only one version.'}</EmptyState></Card>
  );
  return (
    <Card title={c.line ?? 'Compare versions'} padded={false}>
      <div className="dt-scroll">
        <table className="compare">
          <thead><tr><th style={{ width: '90px' }}>Paragraph</th><th style={{ width: '110px' }}>Change</th><th>{c.oldLabel}</th><th>{c.newLabel}</th></tr></thead>
          <tbody>
            {c.rows.map((r) => (
              <tr key={r.para} className={`kind-${r.kind.toLowerCase()}`}>
                <td>{r.para}</td>
                <td><Badge tone={r.kind === 'Added' ? 'green' : r.kind === 'Removed' ? 'red' : r.kind === 'Rewritten' ? 'amber' : 'neutral'}>{r.kind}</Badge></td>
                <td className="old" data-label={c.oldLabel}>{r.oldText}</td>
                <td className="new" data-label={c.newLabel}>{r.newText}{r.note && <div className="cell-sub">{r.note}</div>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
