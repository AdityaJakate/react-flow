import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { FOLLOWING_KEY } from '../features/following/following';
import { renderPage } from '../test/render';
import { FollowingPage } from './FollowingPage';

const store = (items: object[]) => localStorage.setItem(FOLLOWING_KEY, JSON.stringify(items));
afterEach(() => { vi.restoreAllMocks(); localStorage.clear(); });

it('lists what is followed with its kind, link and date, and says it stays in this browser', () => {
  store([
    { kind: 'doc', value: 'md-1', label: 'KYC Directions', since: '2026-12-20T08:00:00Z' },
    { kind: 'dutyType', value: 'board_approval', label: 'Board approval duties', since: '2026-12-21T08:00:00Z' },
    { kind: 'term', value: 'outsourcing', label: '"outsourcing"', since: '2026-12-19T08:00:00Z' },
  ]);
  renderPage(<FollowingPage />, { path: '/following' });
  expect(screen.getByText("Kept in this browser only. Nothing is sent to us, and it won't carry to another browser or device.")).toBeInTheDocument();
  const rows = screen.getAllByRole('listitem');
  expect(rows.map((r) => within(r).getByRole('link').textContent)).toEqual(['Board approval duties', 'KYC Directions', '"outsourcing"']);
  expect(within(rows[0]).getByText('Duty type')).toBeInTheDocument();
  expect(within(rows[1]).getByRole('link')).toHaveAttribute('href', '/documents/md-1');
  expect(within(rows[2]).getByRole('link')).toHaveAttribute('href', '/search?q=outsourcing');
  expect(within(rows[1]).getByText('Following since 20 Dec 2026')).toBeInTheDocument();
});

it('stops following one, says so in its row with Undo focused, and puts it back', () => {
  store([{ kind: 'doc', value: 'md-1', label: 'KYC Directions', since: '2026-12-20T08:00:00Z' }]);
  renderPage(<FollowingPage />, { path: '/following' });
  fireEvent.click(screen.getByRole('button', { name: 'Stop following KYC Directions' }));
  expect(within(screen.getByRole('list')).getByText(/Stopped following KYC Directions\./)).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Undo' })).toHaveFocus();
  expect(JSON.parse(localStorage.getItem(FOLLOWING_KEY)!)).toEqual([]);
  fireEvent.click(screen.getByRole('button', { name: 'Undo' }));
  expect(screen.getByRole('link', { name: 'KYC Directions' })).toBeInTheDocument();
  expect(JSON.parse(localStorage.getItem(FOLLOWING_KEY)!)[0].since).toBe('2026-12-20T08:00:00Z');
});

it('says how to follow when nothing is followed', () => {
  renderPage(<FollowingPage />, { path: '/following' });
  expect(screen.getByRole('heading', { name: "You don't follow anything yet" })).toBeInTheDocument();
});

it("says following doesn't work where storage is blocked", () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
  renderPage(<FollowingPage />, { path: '/following' });
  expect(screen.getByText("Your browser isn't letting this site keep a list, so following doesn't work here.")).toBeInTheDocument();
});
