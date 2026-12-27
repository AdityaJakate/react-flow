import { expect, it } from 'vitest';
import type { Chapter, Link, ParagraphNotice } from '../../api/types';
import { findParagraph, initialOpenChapters, linkGroups, noticeText, paraFromHash, paraUrl } from './reader';

const today = new Date(2026, 11, 26);
const chapters: Chapter[] = [
  { code: 'c1', name: 'Chapter I', paragraphs: [{ no: '1' }, { no: '2' }] },
  { code: 'c2', name: 'Chapter II', paragraphs: [{ no: '11A' }, { no: '41' }] },
  { code: 'c3', name: 'Chapter III', paragraphs: [{ no: '50', changeLabel: 'Inserted' }] },
  { code: 'c4', name: 'Chapter IV', paragraphs: [{ no: '60', notices: [{ documentCode: 'a', title: 'A', statusKind: 'IN_FORCE', kind: 'Changed' }] }] },
  { code: 'c5', name: 'Chapter V', paragraphs: [{ no: '70' }] },
];

it('reads the paragraph from a hash', () => {
  expect(paraFromHash('#para-11A')).toBe('11A');
  expect(paraFromHash('#para-41(1)')).toBe('41(1)');
  expect(paraFromHash('#para-4%201')).toBe('4 1');
  expect(paraFromHash('#ob-o1')).toBeUndefined();
  expect(paraFromHash('#para-')).toBeUndefined();
  expect(paraFromHash('')).toBeUndefined();
});

it('builds the link to one paragraph', () => {
  expect(paraUrl('https://rbi.eqomply.in', 'md-1', '11A')).toBe('https://rbi.eqomply.in/documents/md-1?tab=full#para-11A');
});

it('finds the chapter of a paragraph, or of its parent', () => {
  expect(findParagraph(chapters, '11A')).toEqual({ chapter: 'c2', no: '11A' });
  expect(findParagraph(chapters, '41(1)')).toEqual({ chapter: 'c2', no: '41' });
  expect(findParagraph(chapters, '99')).toBeUndefined();
});

it('opens the first chapter, the changed ones and the one a link points into', () => {
  expect([...initialOpenChapters(chapters)]).toEqual(['c1', 'c3', 'c4']);
  expect([...initialOpenChapters(chapters, 'c5')]).toEqual(['c1', 'c3', 'c4', 'c5']);
  expect([...initialOpenChapters([])]).toEqual([]);
});

const notice = (n: Partial<ParagraphNotice>): ParagraphNotice => ({ documentCode: 'x', title: 'X', statusKind: 'IN_FORCE', kind: 'Changed', ...n });
const sentence = (n: ParagraphNotice) => { const t = noticeText(n, today); return `${t.before}X${t.after}`; };

it.each<[string, Partial<ParagraphNotice>, string]>([
  ['changed, in force', { effectiveOn: '2026-04-01' }, 'Changed by X, in force from 1 Apr 2026.'],
  ['changed, today', { effectiveOn: '2026-12-26' }, 'Changed by X, in force from 26 Dec 2026.'],
  ['changed, future', { effectiveOn: '2027-04-01', statusKind: 'IN_FORCE_FROM' }, 'Will change on 1 Apr 2027, by X.'],
  ['inserted, in force', { kind: 'Inserted', effectiveOn: '2026-04-01' }, 'Inserted by X, in force from 1 Apr 2026.'],
  ['inserted, future', { kind: 'Inserted', effectiveOn: '2027-04-01' }, 'Will be inserted on 1 Apr 2027, by X.'],
  ['deleted, in force', { kind: 'Deleted', effectiveOn: '2026-04-01' }, 'Deleted by X from 1 Apr 2026.'],
  ['deleted, future', { kind: 'Deleted', effectiveOn: '2027-04-01' }, 'Will be deleted on 1 Apr 2027, by X.'],
  ['repealed, in force', { kind: 'Repealed', effectiveOn: '2026-04-01' }, 'Repealed by X from 1 Apr 2026.'],
  ['repealed, future', { kind: 'Repealed', effectiveOn: '2027-04-01' }, 'Will be repealed on 1 Apr 2027, by X.'],
  ['no date', {}, 'Changed by X. Date not given here.'],
  ['a draft', { statusKind: 'DRAFT', effectiveOn: '2027-04-01' }, 'A draft would change this: X.'],
  ['a draft that repeals', { statusKind: 'DRAFT', kind: 'Repealed' }, 'A draft would repeal this: X.'],
])('words a change notice: %s', (_, n, expected) => {
  expect(sentence(notice(n))).toBe(expected);
});

it('groups linked documents by what the relation says, newest first, leaving out empty groups', () => {
  const l = (code: string, relation: string, direction: 'in' | 'out', issuedOn: string): Link => ({
    relation, direction, code, type: 'Amendment', title: code, issuedOn, status: 'In force', statusKind: 'IN_FORCE',
  });
  // As in the real data: the master direction stores "Changed by" links to its amendments.
  const groups = linkGroups([l('a', 'Changed by', 'out', '2024-01-01'), l('b', 'Repeals', 'out', '2025-01-01'),
    l('c', 'Changed by', 'in', '2026-01-01'), l('d', 'Started as', 'out', '2023-01-01'), l('e', 'Linked from: Refers', 'in', '2022-01-01')]);
  expect(groups.map((g) => [g.title, g.links.map((x) => x.code)])).toEqual([
    ['What this document changes', ['b']], ['What changes this document', ['c', 'a']], ['Other links', ['d', 'e']],
  ]);
  expect(linkGroups([l('a', 'Changes', 'in', '2024-01-01')]).map((g) => g.kind)).toEqual(['changes']);
});
