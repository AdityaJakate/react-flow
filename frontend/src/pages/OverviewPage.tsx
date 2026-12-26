import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { daysFromToday, fmtDate, inLastDays } from '../api/format';
import type { DocumentSummary } from '../api/types';
import { AppliesBadge, RbiButton, TypeBadge, ViewButton } from '../components/DocBits';
import { Badge, Collapse, EmptyState, ErrorState, LinkButton, Loading, PageHeader, Segmented, StatCard, Toggle } from '../components/ui';
import { useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';

const PERIODS = [
  { value: '7', label: 'Last week' }, { value: '30', label: '1 month' }, { value: '90', label: '3 months' },
  { value: '180', label: '6 months' }, { value: '365', label: '1 year' }, { value: 'all', label: 'All' },
] as const;
type Period = (typeof PERIODS)[number]['value'];

export function OverviewPage() {
  const { profile } = useProfile();
  const view = useView();
  const navigate = useNavigate();
  const [onlyMine, setOnlyMine] = useState(true);
  const [period, setPeriod] = useState<Period>('180');

  const docs = view.data?.documents ?? [];
  const hasProfile = !!profile?.entityType;
  const scoped = hasProfile && onlyMine ? docs.filter((d) => d.applies) : docs;

  const deadlines = useMemo(() => scoped.filter((d) => d.deadline && daysFromToday(d.deadline.on) >= 0)
    .sort((a, b) => a.deadline!.on.localeCompare(b.deadline!.on)), [scoped]);
  const changed = useMemo(() => scoped.filter((d) => period === 'all' || inLastDays(d.issuedOn, Number(period))), [scoped, period]);
  const drafts = scoped.filter((d) => d.statusKind === 'DRAFT' && /open/i.test(d.statusNote ?? ''));

  if (view.isLoading) return <Loading />;
  if (view.error) return <ErrorState error={view.error} />;

  return (
    <>
      <PageHeader
        title="Overview"
        subtitle={hasProfile ? `What RBI has issued that applies to a ${view.data?.entityTypeName ?? profile!.entityType}.` : 'Everything RBI has issued that is loaded here. Choose your entity type to see what applies to you.'}
        actions={<>
          {hasProfile && <Toggle checked={onlyMine} onChange={setOnlyMine} label="Show only what applies to me" />}
          {!hasProfile && <LinkButton to="/setup" variant="primary" icon="user">Choose your entity type</LinkButton>}
        </>}
      />
      {hasProfile && view.data && !view.data.loaded && (
        <div className="banner">Documents for this entity type aren't loaded yet, so nothing is marked as applying to you. The list shows what RBI has issued for other types.</div>
      )}
      <div className="stats">
        <StatCard label={hasProfile && onlyMine ? 'Apply to you' : 'Documents'} value={scoped.length} tone="blue" onClick={() => navigate('/documents')} />
        <StatCard label="Upcoming deadlines" value={deadlines.length} hint={deadlines[0] ? `Next: ${fmtDate(deadlines[0].deadline!.on)}` : undefined} tone="amber" />
        <StatCard label="Obligations" value={view.data!.obligations.length} tone="green" onClick={() => navigate('/obligations')} />
        <StatCard label="Drafts open for comment" value={drafts.length} />
      </div>

      <Collapse title="Upcoming deadlines" count={deadlines.length}>
        {deadlines.length === 0 ? <EmptyState icon="calendar" title="No upcoming deadlines" /> : (
          <ul className="rows">
            {deadlines.map((d) => <DeadlineRow key={d.code} d={d} />)}
          </ul>
        )}
      </Collapse>

      <Collapse title="What changed" count={changed.length}
                actions={<Segmented label="Period" options={[...PERIODS]} value={period} onChange={setPeriod} />}>
        {changed.length === 0 ? <EmptyState title="Nothing issued in this period" /> : (
          <ul className="rows">
            {changed.map((d) => (
              <li key={d.code} className="row">
                <div className="row-main">
                  <div className="row-meta"><TypeBadge type={d.type} /><span>{fmtDate(d.issuedOn)}</span>{hasProfile && <AppliesBadge doc={d} />}</div>
                  <div className="row-title">{d.shortTitle ?? d.title}</div>
                  {d.line && <div className="row-line">{d.line}</div>}
                </div>
                <div className="row-actions"><RbiButton url={d.sourceUrl} code={d.code} /><ViewButton code={d.code} /></div>
              </li>
            ))}
          </ul>
        )}
      </Collapse>
    </>
  );
}

function DeadlineRow({ d }: { d: DocumentSummary }) {
  const days = daysFromToday(d.deadline!.on);
  return (
    <li className="row">
      <div className="date-pill"><span>{fmtDate(d.deadline!.on)}</span><small>{days === 0 ? 'today' : `in ${days} days`}</small></div>
      <div className="row-main">
        <div className="row-title">{d.deadline!.what}</div>
        <div className="row-meta"><TypeBadge type={d.type} /><span>{d.shortTitle ?? d.title}</span>{days <= 30 && <Badge tone="red">Within 30 days</Badge>}</div>
      </div>
      <div className="row-actions"><ViewButton code={d.code} /></div>
    </li>
  );
}
