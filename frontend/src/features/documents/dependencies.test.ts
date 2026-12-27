import { expect, it } from 'vitest';
import type { DocumentLinkRef } from '../../api/admin';
import { countsText, deleteGroups, dependencyText, linkGroups, relationText } from './dependencies';

const c = (key: string, count: number, label = key) => ({ key, label, count });

it('says one and many in plain words, and falls back to the server label', () => {
  expect(dependencyText(c('duties', 1))).toBe('1 duty');
  expect(dependencyText(c('paragraphs', 1200))).toBe('1,200 paragraphs');
  expect(dependencyText(c('reports', 6))).toBe('6 reader reports');
  expect(dependencyText(c('somethingNew', 2, 'new things'))).toBe('2 new things');
});

it('shows six counts at most, then how many more', () => {
  const many = ['versions', 'chapters', 'paragraphs', 'duties', 'reports', 'faqLinks', 'comparisons', 'documentLinks'].map((k) => c(k, 2));
  expect(countsText(many)).toBe('2 versions, 2 chapters, 2 paragraphs, 2 duties, 2 reader reports, 2 FAQ links and 2 more');
  expect(countsText([c('versions', 3), c('duties', 45)])).toBe('3 versions, 45 duties');
});

it('leaves out empty delete groups', () => {
  expect(deleteGroups({ removedWithIt: [c('duties', 4)], unlinked: [], keptCounts: [c('clicks', 9)] }).map((g) => g.key))
    .toEqual(['removed', 'kept']);
});

it('groups links into changes, changed by and the rest', () => {
  const link = (relation: string, direction: 'in' | 'out', code: string): DocumentLinkRef => ({ relation, direction, code, title: code, type: 'Circular' });
  const groups = linkGroups([link('Changes', 'out', 'a'), link('Changes', 'in', 'b'), link('Refers to', 'in', 'c')]);
  expect(groups.map((g) => [g.label, g.links.map((l) => l.code)])).toEqual([['Changes', ['a']], ['Changed by', ['b']], ['Other links', ['c']]]);
  expect(relationText(groups[2].links[0])).toBe('Refers to this one');
  expect(linkGroups([])).toEqual([]);
});
