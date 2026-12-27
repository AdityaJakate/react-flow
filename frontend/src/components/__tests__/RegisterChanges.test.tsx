import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import type { Change } from '../../api/types';
import { changeLine, RegisterChanges, registerChanges } from '../RegisterChanges';

const change = (c: Partial<Change>): Change => ({ obligationCode: 'o1', obligationTitle: 'Report frauds', kind: 'added', changedAt: '2026-12-01T00:00:00Z', ...c });

it('says what each change did', () => {
  expect(changeLine(change({ kind: 'added', effectiveFrom: '2027-04-01' }))).toBe('From 1 Apr 2027');
  expect(changeLine(change({ kind: 'changed', fields: { title: { old: 'a', new: 'b' }, due: {} } }))).toBe('Changed: title, due rule');
  expect(changeLine(change({ kind: 'changed', fields: { quote: {}, plain: {}, para: {} } }))).toBe("Changed: RBI's text, plain words, paragraph");
  expect(changeLine(change({ kind: 'retired', effectiveFrom: '2027-04-01' }))).toBe('No longer applies from 1 Apr 2027');
  expect(changeLine(change({ kind: 'retired' }))).toBe('No longer applies');
});

it('lists added, then changed, then retired, newest first, and leaves out reviews', () => {
  const rows = registerChanges([
    change({ obligationCode: 'r', kind: 'retired' }),
    change({ obligationCode: 'v', kind: 'reviewed' }),
    change({ obligationCode: 'a-old', kind: 'added', changedAt: '2026-01-01T00:00:00Z' }),
    change({ obligationCode: 'c', kind: 'changed' }),
    change({ obligationCode: 'a-new', kind: 'added', changedAt: '2026-12-01T00:00:00Z' }),
  ]);
  expect(rows.map((c) => c.obligationCode)).toEqual(['a-new', 'a-old', 'c', 'r']);
});

it('links duties to their card, but not retired ones, and shows nothing when there are no changes', () => {
  const { rerender } = render(<MemoryRouter><RegisterChanges changes={[
    change({ obligationCode: 'o1', obligationTitle: 'Report frauds' }),
    change({ obligationCode: 'o2', obligationTitle: 'Old duty', kind: 'retired' }),
  ]} /></MemoryRouter>);
  expect(screen.getByRole('link', { name: 'Report frauds' })).toHaveAttribute('href', '/?tab=obligations#ob-o1');
  expect(screen.queryByRole('link', { name: 'Old duty' })).not.toBeInTheDocument();
  expect(screen.getByRole('heading', { name: /Register changes/ })).toHaveTextContent('2');

  rerender(<MemoryRouter><RegisterChanges changes={[change({ kind: 'reviewed' })]} /></MemoryRouter>);
  expect(screen.queryByRole('heading', { name: /Register changes/ })).not.toBeInTheDocument();
});

it('shows the first 20 and the rest on request', () => {
  const many = Array.from({ length: 25 }, (_, i) => change({ obligationCode: `o${i}`, obligationTitle: `Duty ${i}` }));
  render(<MemoryRouter><RegisterChanges changes={many} /></MemoryRouter>);
  const list = () => within(screen.getByRole('list')).getAllByRole('listitem');
  expect(list()).toHaveLength(20);
  fireEvent.click(screen.getByRole('button', { name: 'Show all 25' }));
  expect(list()).toHaveLength(25);
});

it('names an editor\'s new rule as who it covers', () => {
  expect(changeLine({ obligationCode: 'o', obligationTitle: 'O', kind: 'changed', changedAt: '2026-12-26T08:00:00Z',
    fields: { applicability: { old: 'null', new: '{"attr":"layer"}' }, dutyType: { old: 'process', new: 'return' } } }))
    .toBe('Changed: who it covers, duty type');
});
