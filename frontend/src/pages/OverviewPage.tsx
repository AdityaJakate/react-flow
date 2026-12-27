import { useMemo } from 'react';
import { addDays, fmtDate, isoDay } from '../api/format';
import type { Obligation } from '../api/types';
import { ErrorState, LinkButton, Loading, PageHeader, StatCard } from '../components/ui';
import { DueSection, SinceSection, TakesEffectSection, WhatChangedSection } from '../features/overview/OverviewSections';
import { dueItems, newDocuments, overviewSubtitle, sinceDate, sinceOf, upcomingEvents } from '../features/overview/overview';
import { useRegisterChanges } from '../features/overview/useRegisterChanges';
import { WeeklyEmailCard } from '../features/digest/WeeklyEmailCard';
import { YouFollowSection } from '../features/following/YouFollow';
import { useDigestAvailability } from '../features/digest/useDigest';
import { useProfile } from '../features/profile/profile';
import { useView } from '../features/profile/useView';
import { useScope, useScopedView } from '../features/scope/scope';
import { useLastVisit } from '../hooks/useLastVisit';
import { usePageTitle } from '../hooks/usePageTitle';
import { useScrollToHash } from '../hooks/useScrollToHash';
import { useWatchlist } from '../hooks/useWatchlist';

export function OverviewPage() {
  usePageTitle('Overview');
  const { profile } = useProfile();
  const { hasProfile, mine, link, setScope } = useScope();
  // Documents always come with whether they apply; the register and dates follow the scope.
  const view = useView();
  const scoped = useScopedView();
  const lastVisit = useLastVisit();
  const since = useMemo(() => sinceOf(lastVisit), [lastVisit]);

  const docs = view.data?.documents;
  const changes = useRegisterChanges(since, docs);
  const inScope = useMemo(() => (docs ?? []).filter((d) => !mine || d.applies), [docs, mine]);
  const allNew = useMemo(() => newDocuments(docs ?? [], since), [docs, since]);
  const fresh = useMemo(() => (mine ? allNew.filter((d) => d.applies) : allNew), [allNew, mine]);
  const due = useMemo(() => dueItems(scoped.data?.obligations ?? [], inScope), [scoped.data, inScope]);
  const events = useMemo(() => upcomingEvents(scoped.data?.events ?? []), [scoped.data]);
  const ready = !!view.data && !!scoped.data;
  // The weekly email card shows only once the server says mail is set up, so a link to it waits for that too.
  const digest = useDigestAvailability();
  const following = useWatchlist().items.length;
  useScrollToHash(ready, digest.isFetched);

  if (view.isLoading || scoped.isLoading) return <Loading />;
  if (view.error || scoped.error) return <ErrorState error={view.error ?? scoped.error} />;

  const through = fmtDate(addDays(isoDay(), 90));
  return (
    <>
      <PageHeader
        title="Overview"
        subtitle={hasProfile ? overviewSubtitle(profile!, mine) : 'Everything RBI has issued that is loaded here. Choose your entity type to see what applies to you.'}
        actions={(following > 0 || !hasProfile) && <>
          {following > 0 && <LinkButton to="/following" icon="bookmark">Following ({following})</LinkButton>}
          {!hasProfile && <LinkButton to="/setup" variant="primary" icon="user">Choose your entity type</LinkButton>}
        </>}
      />
      {hasProfile && view.data && !view.data.loaded && (
        <div className="banner">Documents for this entity type aren't loaded yet, so nothing is marked as applying to you. The list shows what RBI has issued for other types.</div>
      )}
      <div className="stats">
        <StatCard label="New since your last visit" value={fresh.length} hint={`Since ${sinceDate(since)}`} tone="blue" to={link('#since')} />
        <StatCard label="Due in the next 30 days" value={due['30'].length} tone="amber" to={link('/obligations?due=30')}
                  hint={due['30'][0] ? `Next: ${fmtDate(due['30'][0].on)}` : undefined} />
        <StatCard label="Due in 31 to 90 days" value={due['31-90'].length} hint={`Through ${through}`} to={link('/obligations?due=31-90')} />
        <StatCard label="Takes effect" value={events.length} tone="blue" to={link('#takes-effect')}
                  hint={events[0]?.on ? `Next: ${fmtDate(events[0].on)}` : 'In the next 12 months'} />
      </div>

      <YouFollowSection since={since} newDocs={allNew} obligations={scoped.data?.obligations ?? NO_DUTIES} />
      <SinceSection since={since} docs={fresh} changes={changes} otherTypes={allNew.length - fresh.length} showApplies={hasProfile}
                    onShowAll={() => setScope('all')} />
      <DueSection window="30" items={due['30']} />
      <DueSection window="31-90" items={due['31-90']} />
      <TakesEffectSection events={events} />
      <WhatChangedSection docs={inScope} showApplies={hasProfile} />
      <WeeklyEmailCard profile={profile} />
    </>
  );
}

const NO_DUTIES: Obligation[] = [];
