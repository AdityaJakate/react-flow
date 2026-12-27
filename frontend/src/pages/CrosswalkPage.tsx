import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { fmtDate } from '../api/format';
import type { CrosswalkResult, CrosswalkRow } from '../api/types';
import { SourceTag } from '../components/SourceTag';
import { StatusBadge } from '../components/StatusBadge';
import { Badge, Card, EmptyState, ErrorState, Loading, PageHeader, TextField } from '../components/ui';
import { destinationTag, foundText, paraText, searchable, searchedLine, sourceLine } from '../features/crosswalk/crosswalk';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { usePageTitle } from '../hooks/usePageTitle';
import { useUrlState } from '../hooks/useUrlState';

export const CROSSWALK_PATH = '/crosswalk';

/** "Where did this circular go?": an old circular and the Master Direction that holds its rules now. */
export function CrosswalkPage() {
  usePageTitle('Where did this circular go?');
  const { get, set } = useUrlState();
  const [typed, setTyped] = useState(get('q') ?? '');
  const settled = useDebouncedValue(typed.trim(), 300);
  const q = searchable(settled) ? settled : '';
  useEffect(() => set({ q: q || undefined }), [q, set]);
  // A blank search still says what is loaded and when it was read. The last answer stays up while the next one
  // comes, so the live count stays in the page and is read out when it changes.
  const result = useQuery({ queryKey: ['crosswalk', q], queryFn: () => api.crosswalk(q), placeholderData: keepPreviousData });

  return (
    <>
      <PageHeader title="Where did this circular go?" subtitle="Find an old RBI circular and the Master Direction that now holds its rules." />
      <Card>
        <div className="stack">
          <TextField label="Circular number or words from its title" type="search" value={typed} onChange={(e) => setTyped(e.target.value)}
                     help="For example DNBR.PD.CC.No.002 or fair practices code." />
          {result.isLoading ? <Loading /> : result.error ? <ErrorState error={result.error} />
            : <Results data={result.data!} q={result.isPlaceholderData ? result.data!.q : q} />}
        </div>
      </Card>
    </>
  );
}

function Results({ data, q }: { data: CrosswalkResult; q: string }) {
  const searching = !!q;
  return (
    <>
      <p className="small count-line" aria-live="polite">{searching ? foundText(data.total, data.rows.length) : ''}</p>
      {!searching && <Loaded data={data} />}
      {searching && data.rows.length === 0 && (
        <EmptyState icon="search" title={`No circular matches "${q}"`}>Try the number as printed on the circular, or fewer words.</EmptyState>
      )}
      {searching && data.rows.length > 0 && (
        <ul className="crosswalk-list">{data.rows.map((r) => <CrosswalkItem key={r.id} row={r} />)}</ul>
      )}
      {searching && <p className="small muted">A circular that isn't found here may still be withdrawn. RBI's own list is the full record.</p>}
    </>
  );
}

/** Before a search: how many old circulars are loaded, from which of RBI's lists, and when they were read. */
function Loaded({ data }: { data: CrosswalkResult }) {
  const loaded = data.sources.filter((s) => s.rows > 0);
  return (
    <div className="small muted">
      <p>{searchedLine(data.sources)}</p>
      {loaded.length > 0 && (
        <ul className="plain-list">
          {loaded.map((s) => (
            <li key={s.source}>{sourceLine(s)}{s.url && <>{' '}<a href={s.url} target="_blank" rel="noopener noreferrer">
              See it on RBI's website<span className="sr-only"> (opens RBI's website)</span></a></>}</li>
          ))}
        </ul>
      )}
    </div>
  );
}

function CrosswalkItem({ row }: { row: CrosswalkRow }) {
  const tag = destinationTag(row);
  return (
    <li className="crosswalk-row">
      <div className="crosswalk-old">
        {row.oldRefNo && <div className="crosswalk-ref">{row.oldRefNo}</div>}
        {(row.oldDate || row.oldDepartment) && (
          <div className="small muted">{[row.oldDate && `Issued ${fmtDate(row.oldDate)}`, row.oldDepartment].filter(Boolean).join(' · ')}</div>
        )}
        {row.oldTitle && <div>{row.oldTitle}</div>}
      </div>
      <div className="crosswalk-arrow"><span aria-hidden className="arrow-across">→</span><span aria-hidden className="arrow-down">↓</span><span className="sr-only">now in</span></div>
      <div className="crosswalk-new">
        {row.to ? (
          <>
            <div className="row-meta">
              <Link className="cell-title" to={`/documents/${encodeURIComponent(row.to.code)}`}>{row.to.title}</Link>
              <StatusBadge status={row.to.status} statusKind={row.to.statusKind} />
            </div>
            <div className="small">{paraText(row)}</div>
            <div className="row-meta crosswalk-tags">
              {tag && <SourceTag tag={tag} />}
              {row.onWithdrawnList && <span className="small muted">Also on RBI's list of withdrawn circulars</span>}
            </div>
          </>
        ) : <NoDestination row={row} />}
      </div>
    </li>
  );
}

/** A row with no Direction to link to: only on RBI's withdrawn list, or a Direction not loaded here yet. */
function NoDestination({ row }: { row: CrosswalkRow }) {
  const listOnly = row.source === 'withdrawn_list';
  return (
    <>
      {listOnly
        ? <Badge dashed>On RBI's list of withdrawn circulars</Badge>
        : <div className="row-meta">{destinationTag(row) && <SourceTag tag={destinationTag(row)} />}</div>}
      <p className="small">{listOnly
        ? "RBI lists it as withdrawn but doesn't say where its rules went."
        : "The Master Direction that replaced it isn't in this library yet."}</p>
      {row.sourceUrl && (
        <a className="small" href={row.sourceUrl} target="_blank" rel="noopener noreferrer">
          {listOnly ? "See RBI's list" : "See RBI's page"}<span className="sr-only"> (opens RBI's website)</span>
        </a>
      )}
    </>
  );
}
