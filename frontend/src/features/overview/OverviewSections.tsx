import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQueries } from '@tanstack/react-query';
import { api } from '../../api/client';
import { daysFromToday, fmtDate, fmtInstant, inDaysText, inLastDays, type DueWindow } from '../../api/format';
import type { DocumentSummary, TakesEffectEvent } from '../../api/types';
import { AppliesBadge, RbiButton, TypeBadge } from '../../components/DocBits';
import { DutyTypeBadge, FunctionChips } from '../../components/DutyBadges';
import { SourceTag } from '../../components/SourceTag';
import { StatusBadge } from '../../components/StatusBadge';
import { Badge, Card, Collapse, EmptyState, Icon, Segmented, TextButton } from '../../components/ui';
import { useScope } from '../scope/scope';
import {
  LIST_CAP, addedLate, changeCounts, commentLine, countsText, sinceDate, type DueItem, type Since,
} from './overview';

const docPath = (code: string) => `/documents/${encodeURIComponent(code)}`;

/** The first rows of a long list, with a button for the rest. */
function useCapped<T>(rows: T[], cap = LIST_CAP) {
  const [all, setAll] = useState(false);
  const shown = all ? rows : rows.slice(0, cap);
  const more = rows.length > cap
    ? <p className="small list-more"><TextButton onClick={() => setAll(!all)}>{all ? 'Show fewer' : `Show all ${rows.length}`}</TextButton></p>
    : null;
  return { shown, more };
}

/** A document's type, status, issue date and whether it applies to you. */
function DocMeta({ d, showApplies, showStatus }: { d: DocumentSummary; showApplies: boolean; showStatus: boolean }) {
  return (
    <div className="row-meta">
      <TypeBadge type={d.type} />
      {showStatus && <StatusBadge status={d.status} statusKind={d.statusKind} />}
      <span>Issued {fmtDate(d.issuedOn)}</span>
      {showApplies && <AppliesBadge doc={d} />}
    </div>
  );
}

function NewDocumentRow({ d, showApplies, firstVisit }: { d: DocumentSummary; showApplies: boolean; firstVisit: boolean }) {
  const { link } = useScope();
  const comment = commentLine(d);
  return (
    <li className="row">
      <div className="row-main">
        <DocMeta d={d} showApplies={showApplies} showStatus />
        <div className="row-title"><Link to={link(docPath(d.code))}>{d.shortTitle ?? d.title}</Link></div>
        {d.line && <div className="row-line">{d.line}</div>}
        {(comment || (!firstVisit && addedLate(d))) && (
          <div className="row-meta">
            {!firstVisit && addedLate(d) && <span>Added here {fmtInstant(d.addedAt)}</span>}
            {comment && <span>{comment}</span>}
          </div>
        )}
      </div>
    </li>
  );
}

/** Register changes, one row per new document, read from each document's own change list. */
function RegisterChangeRows({ docs, since }: { docs: DocumentSummary[]; since: Since }) {
  const { link } = useScope();
  const results = useQueries({ queries: docs.map((d) => ({ queryKey: ['changes', d.code], queryFn: () => api.changes(d.code), staleTime: 300_000 })) });
  const loading = results.some((r) => r.isLoading);
  const rows = docs.map((d, i) => ({ d, text: countsText(changeCounts(results[i].data ?? [], since)) })).filter((r) => r.text);
  const { shown, more } = useCapped(rows);
  if (rows.length === 0) return loading ? <p className="small muted" role="status">Checking the register…</p> : null;
  return (
    <>
      <h3 className="sub">Register changes</h3>
      <ul className="rows compact">
        {shown.map(({ d, text }) => (
          <li key={d.code} className="row">
            <div className="row-main">
              <div className="row-title"><Link to={link(`${docPath(d.code)}?tab=summary`)}>{d.shortTitle ?? d.title}</Link></div>
              <div className="row-meta"><span>{text}</span></div>
            </div>
          </li>
        ))}
      </ul>
      {more}
    </>
  );
}

/** Most documents the register-change counts are read for: each is one request. */
export const MAX_CHANGE_LOOKUPS = 50;

/** What was added since this browser last opened the overview, and what that did to the register. */
export function SinceSection({ since, docs, otherTypes, showApplies, onShowAll }:
  { since: Since; docs: DocumentSummary[]; otherTypes: number; showApplies: boolean; onShowAll?: () => void }) {
  const { mine } = useScope();
  const date = sinceDate(since);
  const { shown, more } = useCapped(docs);
  const lookups = useMemo(() => docs.slice(0, MAX_CHANGE_LOOKUPS), [docs]);
  return (
    <Card id="since" title="Since your last visit">
      <p className="muted">
        {since.firstVisit
          ? `Since ${date} (30 days ago). From now on this browser remembers when you were last here.`
          : `Since ${date}, your last visit here.`}
      </p>
      {docs.length === 0 ? (
        <EmptyState icon="calendar" title={`Nothing new since ${date}`}>
          {mine ? "Nothing that applies to you was added, and your register hasn't changed." : 'No documents were added.'}
        </EmptyState>
      ) : (
        <>
          <h3 className="sub">New documents</h3>
          <ul className="rows compact">{shown.map((d) => <NewDocumentRow key={d.code} d={d} showApplies={showApplies} firstVisit={since.firstVisit} />)}</ul>
          {more}
          <RegisterChangeRows docs={lookups} since={since} />
        </>
      )}
      {mine && otherTypes > 0 && onShowAll && (
        <p className="small muted since-foot">
          {otherTypes === 1 ? '1 more issued for other entity types.' : `${otherTypes} more issued for other entity types.`}
          {' '}<TextButton onClick={onShowAll}>Show them</TextButton>
        </p>
      )}
    </Card>
  );
}

/** The date a duty falls due, and how far off it is. Amber only for the next 30 days. */
function DatePill({ on, soon, repeats }: { on: string; soon: boolean; repeats?: string }) {
  return (
    <div className="date-col">
      <div className={`date-pill ${soon ? '' : 'date-pill-later'}`}>
        <span>{fmtDate(on)}</span><small>{inDaysText(daysFromToday(on))}</small>
        {soon && <span className="sr-only">Due soon</span>}
      </div>
      {repeats && <span className="small muted">{repeats}</span>}
    </div>
  );
}

function DueRow({ item, soon }: { item: DueItem; soon: boolean }) {
  const { link } = useScope();
  const o = item.obligation, d = item.document;
  return (
    <li className="row due-row">
      <DatePill on={item.on} soon={soon} repeats={item.repeats} />
      <div className="row-main">
        {o ? <>
          <div className="row-title"><Link to={link(`${docPath(o.documentCode)}?tab=obligations#ob-${encodeURIComponent(o.code)}`)}>{o.title}</Link></div>
          <div className="row-meta">
            <DutyTypeBadge type={o.dutyType} /><FunctionChips functions={o.functions} /><SourceTag tag={o.sourceTag} />
            <span>{o.documentTitle}{o.para ? `, para ${o.para}` : ''}</span>
          </div>
        </> : d && <>
          <div className="row-title"><Link to={link(docPath(d.code))}>{d.deadline!.what}</Link></div>
          <div className="row-meta"><TypeBadge type={d.type} /><span>{d.shortTitle ?? d.title}</span></div>
        </>}
      </div>
    </li>
  );
}

const DUE_TITLES: Record<DueWindow, { title: string; empty: string }> = {
  '30': { title: 'Due in the next 30 days', empty: 'Nothing due in the next 30 days' },
  '31-90': { title: 'Due in 31 to 90 days', empty: 'Nothing due between 31 and 90 days' },
};

export function DueSection({ window, items }: { window: DueWindow; items: DueItem[] }) {
  const { link } = useScope();
  const { shown, more } = useCapped(items);
  const t = DUE_TITLES[window];
  return (
    <Collapse title={t.title} count={items.length}>
      {items.length === 0 ? <EmptyState icon="calendar" title={t.empty} /> : (
        <>
          <ul className="rows">{shown.map((i) => <DueRow key={i.key} item={i} soon={window === '30'} />)}</ul>
          {more}
        </>
      )}
      <p className="small muted due-note">
        Duties with no fixed date, or a repeat we can't date exactly, aren't listed. <Link to={link('/obligations')}>See them in the register.</Link>
      </p>
    </Collapse>
  );
}

/** Dates when rules start to apply. Kept apart from what falls due: a start date is not a duty by itself. */
export function TakesEffectSection({ events }: { events: TakesEffectEvent[] }) {
  const { link } = useScope();
  const { shown, more } = useCapped(events);
  return (
    <Card id="takes-effect" title={<>Takes effect <span className="count">{events.length}</span></>}>
      {events.length === 0 ? <EmptyState icon="calendar" title="No rules take effect in the next 12 months." /> : (
        <>
          <ul className="rows compact">
            {shown.map((e) => (
              <li key={`${e.documentCode}-${e.obligationCode ?? 'doc'}`} className="row">
                <div className="row-main">
                  <div className="row-meta"><Badge tone="blue"><Icon name="calendar" size={12} /> Takes effect {fmtDate(e.on)}</Badge></div>
                  <div className="row-title">
                    <Link to={link(e.obligationCode ? `${docPath(e.documentCode)}?tab=obligations#ob-${encodeURIComponent(e.obligationCode)}` : docPath(e.documentCode))}>
                      {e.obligationCode ? e.title : e.documentTitle}</Link>
                  </div>
                  {e.obligationCode && <div className="row-meta"><span>{e.documentTitle}</span></div>}
                  <div className="row-line">The rules in it start on this date. Not a duty by itself.</div>
                </div>
              </li>
            ))}
          </ul>
          {more}
        </>
      )}
    </Card>
  );
}

const PERIODS = [{ value: '30', label: '30 days' }, { value: '365', label: '1 year' }, { value: 'all', label: 'All' }] as const;
type Period = (typeof PERIODS)[number]['value'];

/** What RBI issued in a period, drafts with their comment dates. */
export function WhatChangedSection({ docs, showApplies }: { docs: DocumentSummary[]; showApplies: boolean }) {
  const { link } = useScope();
  const [period, setPeriod] = useState<Period>('30');
  const changed = useMemo(() => docs.filter((d) => period === 'all' || inLastDays(d.issuedOn, Number(period))), [docs, period]);
  const { shown, more } = useCapped(changed);
  return (
    <Collapse title="What changed" count={changed.length}
              actions={<Segmented label="Period" options={[...PERIODS]} value={period} onChange={setPeriod} />}>
      {changed.length === 0 ? <EmptyState title="Nothing issued in this period" /> : (
        <>
          <ul className="rows">
            {shown.map((d) => {
              const comment = commentLine(d);
              return (
                <li key={d.code} className="row">
                  <div className="row-main">
                    <DocMeta d={d} showApplies={showApplies} showStatus={d.statusKind === 'DRAFT'} />
                    <div className="row-title"><Link to={link(docPath(d.code))}>{d.shortTitle ?? d.title}</Link></div>
                    {d.line && <div className="row-line">{d.line}</div>}
                    {comment && <div className="row-meta"><span>{comment}</span></div>}
                  </div>
                  <div className="row-actions"><RbiButton url={d.sourceUrl} code={d.code} /></div>
                </li>
              );
            })}
          </ul>
          {more}
        </>
      )}
    </Collapse>
  );
}
