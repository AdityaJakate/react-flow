import { expect, it } from 'vitest';
import type { SiteChange } from '../../api/types';
import { documentSummary, obligation } from '../../test/fixtures';
import {
  FOLLOW_LIMIT, addFollow, followLink, followedNews, matchedOnText, obligationMatches, parseFollowing, removeFollow, rowWhen, themeLabel,
  youFollowIntro, type FollowItem,
} from './following';

const item = (i: Partial<FollowItem>): FollowItem => ({ kind: 'doc', value: 'md-1', label: 'KYC Directions', since: '2026-12-20T00:00:00Z', ...i });
const change = (c: Partial<SiteChange>): SiteChange => ({ obligationCode: 'o1', obligationTitle: 'Keep records', kind: 'changed',
  changedAt: '2026-12-22T08:00:00Z', documentCode: 'md-1', documentTitle: 'KYC Directions', ...c });

it('reads the stored list, dropping anything malformed', () => {
  expect(parseFollowing(null)).toEqual([]);
  expect(parseFollowing('not json')).toEqual([]);
  expect(parseFollowing('{"a":1}')).toEqual([]);
  expect(parseFollowing(JSON.stringify([item({}), { kind: 'nope', value: 'x', label: 'x', since: 'x' }, { kind: 'doc' }]))).toEqual([item({})]);
});

it('keeps one of each item and drops a date that is not a date', () => {
  expect(parseFollowing(JSON.stringify([item({}), item({ label: 'again' }), item({ value: 'md-2', since: 'soon' })]))).toEqual([item({})]);
});

it('adds to the top once, up to 50, and removes', () => {
  const one = addFollow([], item({}));
  expect(one).toEqual({ list: [item({})], outcome: 'added' });
  expect(addFollow(one.list, item({ label: 'again' })).outcome).toBe('already');
  const full = Array.from({ length: FOLLOW_LIMIT }, (_, i) => item({ value: `d${i}` }));
  expect(addFollow(full, item({ value: 'new' })).outcome).toBe('full');
  expect(removeFollow(one.list, { kind: 'doc', value: 'md-1' })).toEqual([]);
});

it('leads each kind to its page', () => {
  expect(followLink({ kind: 'doc', value: 'md 1' })).toBe('/documents/md%201');
  expect(followLink({ kind: 'dutyType', value: 'board_approval' })).toBe('/obligations?type=board_approval');
  expect(followLink({ kind: 'who', value: 'cco' })).toBe('/obligations?who=cco');
  expect(followLink({ kind: 'term', value: 'outsourcing' })).toBe('/search?q=outsourcing');
});

it('labels themes as their buttons read, and says what they matched on', () => {
  expect(themeLabel('dutyType', 'board_approval')).toBe('Board approval duties');
  expect(themeLabel('who', 'cco')).toBe('CCO duties');
  expect(themeLabel('term', 'outsourcing')).toBe('"outsourcing"');
  expect(matchedOnText({ kind: 'dutyType', value: 'board_approval' })).toBe('duty type Board approval');
  expect(matchedOnText({ kind: 'who', value: 'cco' })).toBe('who CCO');
  expect(matchedOnText({ kind: 'term', value: 'outsourcing' })).toBe('search term "outsourcing"');
  expect(matchedOnText({ kind: 'doc', value: 'md-1' })).toBeUndefined();
});

it('matches duties to a theme by type, Who or words', () => {
  const o = obligation({ dutyType: 'board_approval', functions: ['cco'], title: 'Approve the Outsourcing policy' });
  expect(obligationMatches({ kind: 'dutyType', value: 'board_approval' }, o)).toBe(true);
  expect(obligationMatches({ kind: 'who', value: 'board' }, o)).toBe(false);
  expect(obligationMatches({ kind: 'term', value: 'outsourcing' }, o)).toBe(true);
  expect(obligationMatches({ kind: 'doc', value: 'md-1' }, o)).toBe(false);
});

it("lists a followed document's changes and a theme's, newest first, leaving reviews out", () => {
  const news = followedNews([item({}), item({ kind: 'dutyType', value: 'board_approval', label: 'Board approval duties' })], {
    changes: [
      change({ obligationCode: 'o1', changedAt: '2026-12-21T08:00:00Z', kind: 'added' }),
      change({ obligationCode: 'o2', obligationTitle: 'Approve policy', documentCode: 'md-2', changedAt: '2026-12-23T08:00:00Z' }),
      change({ obligationCode: 'o1', kind: 'reviewed', changedAt: '2026-12-24T08:00:00Z' }),
    ],
    newDocs: [documentSummary({ code: 'md-3', title: 'Board Directions', addedAt: '2026-12-25T08:00:00Z' })],
    obligations: [obligation({ code: 'o2', documentCode: 'md-2', dutyType: 'board_approval' }), obligation({ code: 'o3', documentCode: 'md-3', dutyType: 'board_approval' })],
  });
  expect(news[0].rows.map((r) => `${rowWhen(r)}: ${r.title}`)).toEqual(['New 21 Dec 2026: Keep records']);
  expect(news[0].rows[0].to).toBe('/documents/md-1?tab=obligations#ob-o1');
  expect(news[1].rows.map((r) => `${rowWhen(r)}: ${r.title}`)).toEqual(['New 25 Dec 2026: Board Directions', 'Amended 23 Dec 2026: Approve policy']);
  expect(youFollowIntro(news, '15 Dec 2026')).toBe('3 changes for 2 things you follow since 15 Dec 2026.');
});

it('finds a search term in change and document titles too', () => {
  const news = followedNews([item({ kind: 'term', value: 'gold', label: '"gold"' })], {
    changes: [change({ obligationTitle: 'Value the gold' })], newDocs: [documentSummary({ code: 'g', title: 'Gold Loan Directions', addedAt: '2026-12-25T00:00:00Z' })],
    obligations: [],
  });
  expect(news[0].rows).toHaveLength(2);
});

it('says when nothing is new, in the singular too', () => {
  expect(youFollowIntro([{ item: item({}), rows: [] }], '15 Dec 2026')).toBe('Nothing new for what you follow since 15 Dec 2026.');
  expect(youFollowIntro([{ item: item({}), rows: [{ key: 'k', word: 'New', at: '2026-12-25T00:00:00Z', title: 't', to: '/' }] }], '15 Dec 2026'))
    .toBe('1 change for 1 thing you follow since 15 Dec 2026.');
});
