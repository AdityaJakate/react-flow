import { useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { fmtDate } from '../api/format';
import type { RbiReturn, ReturnDuty } from '../api/types';
import { Card, DataTable, ErrorState, Loading, PageHeader, TextButton, type Column } from '../components/ui';
import { useProfile } from '../features/profile/profile';
import { RegisterSubnav } from '../features/register/RegisterSubnav';
import { ReturnDueCell } from '../features/returns/ReturnDue';
import { ReturnsCalendarButton } from '../features/returns/ReturnsCalendarButton';
import { RETURNS_NOTE, calendarCount, calendarLine, dutiesShown, dutyLink, footnoteText, returnSearchText, returnsSubtitle } from '../features/returns/returns';
import { useScope } from '../features/scope/scope';
import { shortenTitle, usePageTitle } from '../hooks/usePageTitle';

const COLUMNS: Column<RbiReturn>[] = [
  { key: 'name', header: 'Return', narrow: 'title', sortValue: (r) => r.name.toLowerCase(), render: (r) => (
      <div>
        <div className="cell-title">{r.name}</div>
        {r.code && <div className="cell-sub">{r.code}</div>}
        {footnoteText(r.footnote) && <div className="cell-sub">{footnoteText(r.footnote)}</div>}
      </div>) },
  { key: 'frequency', header: 'Frequency', width: '160px', render: (r) => r.frequency, sortValue: (r) => r.frequency },
  { key: 'due', header: 'Due', width: '220px', render: (r) => <ReturnDueCell due={r.due} />, sortValue: (r) => r.due?.nextDueOn ?? (r.due ? '9' : undefined) },
  { key: 'filer', header: 'Who files', width: '240px', render: (r) => <span className="cell-sub">{r.filer}</span> },
  { key: 'mode', header: 'Mode', width: '120px', render: (r) => r.mode, sortValue: (r) => r.mode },
  { key: 'duties', header: 'Linked duties (our mapping)', width: '300px', narrow: 'full', render: (r) => <LinkedDuties duties={r.duties} />,
    sortValue: (r) => -r.duties.length },
];

/** RBI's List of Returns Submitted to RBI, with the duties here that name each return. */
export function ReturnsPage() {
  usePageTitle('Returns to RBI');
  const { profile } = useProfile();
  const { mine } = useScope();
  const asked = mine ? profile : undefined;
  const q = useQuery({ queryKey: ['returns', asked], queryFn: () => api.returns(asked) });
  const rows = q.data?.rows ?? NONE;
  const source = q.data?.sources[0];
  const ready = calendarCount(rows);

  return (
    <>
      <PageHeader title="Returns to RBI" subtitle={returnsSubtitle(mine ? profile?.entityType : undefined)}
                  actions={q.data && <ReturnsCalendarButton ready={ready} profile={asked} />} />
      <RegisterSubnav />
      {q.isLoading ? <Loading /> : q.error ? <ErrorState error={q.error} /> : (
        <>
          <p className="small muted">{calendarLine(ready, rows.length)}</p>
          <p className="note register-note">
            {RETURNS_NOTE}
            {source && <>{' '}From <a href={source.url} target="_blank" rel="noopener noreferrer">RBI's List of Returns Submitted to RBI
              <span className="sr-only"> (opens RBI's website)</span></a>, read on {fmtDate(source.readOn)}.</>}
          </p>
          <Card padded={false}>
            <DataTable rows={rows} columns={COLUMNS} rowKey={(r) => String(r.id)} searchText={returnSearchText}
                       searchPlaceholder="Search returns" pageSize={25}
                       emptyText="No returns loaded for this entity type yet." />
          </Card>
        </>
      )}
    </>
  );
}

const NONE: RbiReturn[] = [];

function LinkedDuties({ duties }: { duties: ReturnDuty[] }) {
  const [all, setAll] = useState(false);
  const { shown, more } = useMemo(() => dutiesShown(duties), [duties]);
  // "and 3 more" goes away when pressed, so the keyboard moves on to the first duty it showed.
  const firstMore = useRef<HTMLAnchorElement>(null);
  useEffect(() => { if (all) firstMore.current?.focus(); }, [all]);
  if (duties.length === 0) return <span className="muted">None found here</span>;
  return (
    <ul className="plain-list">
      {(all ? duties : shown).map((d, i) => (
        <li key={d.code}><Link ref={i === shown.length ? firstMore : undefined} to={dutyLink(d)} title={d.title}>{shortenTitle(d.title)}</Link></li>
      ))}
      {more > 0 && !all && <li><TextButton onClick={() => setAll(true)}>and {more} more</TextButton></li>}
    </ul>
  );
}
