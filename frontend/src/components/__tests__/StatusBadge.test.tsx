import { render, screen } from '@testing-library/react';
import type { StatusKind } from '../../api/types';
import { StatusBadge, statusGroup, statusNoteShown, statusRank, statusTone } from '../StatusBadge';

it.each<[StatusKind, string, string]>([
  ['IN_FORCE', 'In force', 'badge-green'],
  ['AMENDED', 'In force, amended 22 Dec 2026', 'badge-green'],
  ['PARTLY_IN_FORCE', 'Partly in force', 'badge-green'],
  ['IN_FORCE_FROM', 'In force from 1 Apr 2027', 'badge-blue'],
  ['ISSUED', 'Issued', 'badge-blue'],
  ['DRAFT', 'Draft', 'badge-amber'],
  ['SUPERSEDED', 'Superseded', 'badge-neutral'],
  ['REPEALED', 'Repealed', 'badge-neutral'],
  ['WITHDRAWN', 'Withdrawn', 'badge-neutral'],
])('%s shows the server\'s words with its tone', (kind, label, cls) => {
  render(<StatusBadge status={label} statusKind={kind} />);
  expect(screen.getByText(label)).toHaveClass('badge', cls);
});

it('groups and sorts in force first, ended last', () => {
  expect(statusGroup('AMENDED')).toBe('in_force');
  expect(statusGroup('IN_FORCE_FROM')).toBe('coming');
  expect(statusGroup('WITHDRAWN')).toBe('ended');
  const kinds: StatusKind[] = ['WITHDRAWN', 'DRAFT', 'IN_FORCE_FROM', 'IN_FORCE'];
  expect([...kinds].sort((a, b) => statusRank(a) - statusRank(b))).toEqual(['IN_FORCE', 'IN_FORCE_FROM', 'DRAFT', 'WITHDRAWN']);
  expect(statusTone('REPEALED')).toBe('neutral');
});

it('shows the editors\' note only where it adds something', () => {
  expect(statusNoteShown({ status: 'Draft', statusKind: 'DRAFT', statusNote: 'Open for comments till 31 Jan 2027' })).toBe('Open for comments till 31 Jan 2027');
  expect(statusNoteShown({ status: 'Withdrawn', statusKind: 'WITHDRAWN', statusNote: "Latest on RBI's list" })).toBeUndefined();
  expect(statusNoteShown({ status: 'In force', statusKind: 'IN_FORCE', statusNote: 'In force' })).toBeUndefined();
  expect(statusNoteShown({ status: 'In force', statusKind: 'IN_FORCE' })).toBeUndefined();
});
