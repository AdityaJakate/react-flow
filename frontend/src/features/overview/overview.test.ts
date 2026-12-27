import { expect, it } from 'vitest';
import type { Change, SiteChange } from '../../api/types';
import { documentSummary, obligation } from '../../test/fixtures';
import {
  addedLate, changeCounts, changesByDocument, commentLine, countsText, dueItems, newDocuments, overviewSubtitle, sinceDate, sinceInstant, sinceOf, upcomingEvents, withArticle,
} from './overview';

const today = new Date(2026, 11, 26, 12);

it('starts a first visit 30 days ago, and a later one at the stored time', () => {
  const first = sinceOf(undefined, today);
  expect(first).toEqual({ firstVisit: true, day: '2026-11-26' });
  expect(sinceDate(first)).toBe('26 Nov 2026');
  const later = sinceOf('2026-12-15T09:00:00.000Z', today);
  expect(later).toEqual({ firstVisit: false, at: '2026-12-15T09:00:00.000Z' });
  expect(sinceDate(later)).toBe('15 Dec 2026');
});

it('on a first visit counts documents issued in the last 30 days, since every document was added on the same day', () => {
  const docs = [
    documentSummary({ code: 'old', issuedOn: '2026-10-01', addedAt: '2026-12-26T08:00:00Z' }),
    documentSummary({ code: 'new', issuedOn: '2026-12-22', addedAt: '2026-12-26T08:00:00Z' }),
    documentSummary({ code: 'edge', issuedOn: '2026-11-26', addedAt: '2026-12-26T08:00:00Z' }),
  ];
  expect(newDocuments(docs, sinceOf(undefined, today), today).map((d) => d.code)).toEqual(['new', 'edge']);
});

it('on later visits counts documents added after the last visit, newest first', () => {
  const docs = [
    documentSummary({ code: 'before', issuedOn: '2026-12-20', addedAt: '2026-12-14T08:00:00Z' }),
    documentSummary({ code: 'a', issuedOn: '2026-12-20', addedAt: '2026-12-16T08:00:00Z' }),
    documentSummary({ code: 'b', issuedOn: '2025-01-01', addedAt: '2026-12-18T08:00:00Z' }),
    documentSummary({ code: 'none', issuedOn: '2026-12-20' }),
  ];
  expect(newDocuments(docs, sinceOf('2026-12-15T09:00:00Z', today), today).map((d) => d.code)).toEqual(['b', 'a']);
});

it('says when a document was added more than a week after it was issued', () => {
  expect(addedLate({ issuedOn: '2026-12-10', addedAt: '2026-12-23T08:00:00Z' })).toBe(true);
  expect(addedLate({ issuedOn: '2026-12-16', addedAt: '2026-12-23T08:00:00Z' })).toBe(false);
  expect(addedLate({ issuedOn: '2026-12-10' })).toBe(false);
});

it('words a draft\'s comment date, and nothing for other documents', () => {
  expect(commentLine({ statusKind: 'DRAFT', commentBy: '2027-01-15' }, today)).toBe('Comments by 15 Jan 2027');
  expect(commentLine({ statusKind: 'DRAFT', commentBy: '2026-12-01' }, today)).toBe('Comments closed 1 Dec 2026');
  expect(commentLine({ statusKind: 'DRAFT' }, today)).toBe("Comment date not given here. Check RBI's page.");
  expect(commentLine({ statusKind: 'IN_FORCE', commentBy: '2027-01-15' }, today)).toBeUndefined();
});

it('lists what falls due in each window, with repeating duties and document deadlines, but not drafts', () => {
  const due = dueItems(
    [
      obligation({ code: 'fixed', due: { kind: 'fixed', dueOn: '2027-01-20' } }),
      obligation({ code: 'monthly', due: { kind: 'recurring', frequency: 'monthly', text: 'Monthly, by the 7th', event: 'by the 7th' } }),
      obligation({ code: 'later', due: { kind: 'fixed', dueOn: '2027-03-01' } }),
      obligation({ code: 'loose', due: { kind: 'recurring', frequency: 'quarterly', text: 'Quarterly' } }),
      obligation({ code: 'undated', due: { kind: 'undated' } }),
    ],
    [
      documentSummary({ code: 'dl', deadline: { on: '2027-01-02', what: 'Submit the return' } }),
      documentSummary({ code: 'draft', statusKind: 'DRAFT', deadline: { on: '2027-01-03', what: 'Comments' } }),
    ],
    today,
  );
  expect(due['30'].map((i) => [i.key, i.on])).toEqual([['d-dl', '2027-01-02'], ['o-monthly', '2027-01-07'], ['o-fixed', '2027-01-20']]);
  expect(due['30'][1].repeats).toBe('Every month, by the 7th');
  expect(due['31-90'].map((i) => i.key)).toEqual(['o-later']);
});

it('keeps takes-effect dates for the next 12 months, soonest first', () => {
  const e = (on?: string) => ({ documentCode: on ?? 'x', documentTitle: 'D', title: 'Takes effect', on });
  expect(upcomingEvents([e('2027-04-01'), e('2026-12-01'), e('2028-01-01'), e(undefined), e('2027-01-01')], today).map((x) => x.on))
    .toEqual(['2027-01-01', '2027-04-01']);
});

it('counts register changes after the period started, leaving out reviews and zero parts', () => {
  const c = (kind: Change['kind'], changedAt: string): Change => ({ obligationCode: 'o', obligationTitle: 'O', kind, changedAt });
  const counts = changeCounts([c('added', '2026-12-20T00:00:00Z'), c('added', '2026-12-21T00:00:00Z'), c('retired', '2026-12-20T00:00:00Z'),
    c('reviewed', '2026-12-20T00:00:00Z'), c('changed', '2026-12-01T00:00:00Z')], sinceOf('2026-12-15T00:00:00Z', today));
  expect(counts).toEqual({ added: 2, changed: 0, retired: 1 });
  expect(countsText(counts)).toBe('2 added · 1 retired');
  expect(countsText({ added: 34, changed: 3, retired: 7 })).toBe('34 added · 3 changed · 7 retired');
});

it('words the subtitle for the entity, or for everything', () => {
  expect(withArticle('NBFC')).toBe('an NBFC');
  expect(withArticle('PB')).toBe('a PB');
  expect(withArticle('UCB')).toBe('a UCB');
  expect(overviewSubtitle({ entityType: 'NBFC', layer: 'Middle Layer' }, true)).toBe("What's new and what falls due for an NBFC in the Middle Layer.");
  expect(overviewSubtitle({ entityType: 'SCB' }, true)).toBe("What's new and what falls due for an SCB.");
  expect(overviewSubtitle({ entityType: 'SCB' }, false)).toBe('Everything RBI has issued that is loaded here, for every entity type.');
});

it('asks the change feed from the start of the period, as a UTC instant', () => {
  expect(sinceInstant(sinceOf('2026-12-15T09:00:00.000Z', today))).toBe('2026-12-15T09:00:00.000Z');
  expect(sinceInstant(sinceOf(undefined, today))).toBe(new Date(2026, 10, 26).toISOString());
});

it('turns the site-wide change feed into one row per document, newest first, without review-only rows', () => {
  const sc = (documentCode: string, kind: SiteChange['kind'], changedAt = '2026-12-20T00:00:00Z'): SiteChange =>
    ({ obligationCode: `${documentCode}-${kind}`, obligationTitle: 'X', kind, changedAt, documentCode, documentTitle: `Title of ${documentCode}` });
  const feed = [sc('b', 'added', '2026-12-22T00:00:00Z'), sc('a', 'changed'), sc('b', 'added'), sc('b', 'retired'),
    sc('c', 'reviewed'), sc('a', 'added', '2026-12-01T00:00:00Z')];
  const rows = changesByDocument(feed, sinceOf('2026-12-15T00:00:00Z', today), (code) => (code === 'a' ? 'Short a' : undefined));
  expect(rows).toEqual([
    { code: 'b', title: 'Title of b', text: '2 added · 1 retired' },
    { code: 'a', title: 'Short a', text: '1 changed' },
  ]);
});
