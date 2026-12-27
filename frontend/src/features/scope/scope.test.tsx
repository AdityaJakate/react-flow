import { act, fireEvent, render, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, expect, it } from 'vitest';
import { ProfileProvider } from '../profile/profile';
import { ScopeSwitch } from './ScopeSwitch';
import { scopeOf, useScope, withScope } from './scope';

afterEach(() => localStorage.clear());

const withProfile = () => localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC', layer: 'Middle Layer' }));
const wrapper = (path: string) => ({ children }: { children: ReactNode }) => (
  <ProfileProvider><MemoryRouter initialEntries={[path]}>{children}</MemoryRouter></ProfileProvider>
);

it('defaults to what applies with a profile, and to everything without one', () => {
  expect(scopeOf(null, true)).toBe('mine');
  expect(scopeOf('all', true)).toBe('all');
  expect(scopeOf('nonsense', true)).toBe('mine');
  expect(scopeOf('mine', false)).toBe('all');
});

it('keeps the scope in links, writing only "all"', () => {
  expect(withScope('/obligations?due=30', 'all')).toBe('/obligations?due=30&scope=all');
  expect(withScope('/obligations?scope=all&due=30', 'mine')).toBe('/obligations?due=30');
  expect(withScope('/documents/md-1?tab=obligations#ob-o1', 'all')).toBe('/documents/md-1?tab=obligations&scope=all#ob-o1');
  expect(withScope('#since', 'all')).toBe('?scope=all#since');
  expect(withScope('#since', 'mine')).toBe('#since');
  expect(withScope('/overview', 'mine')).toBe('/overview');
});

it('reads and writes the scope in the address, keeping other params', () => {
  withProfile();
  const { result } = renderHook(() => ({ s: useScope(), loc: useLocation() }), { wrapper: wrapper('/obligations?due=30') });
  expect(result.current.s.scope).toBe('mine');
  expect(result.current.s.mine).toBe(true);
  act(() => result.current.s.setScope('all'));
  expect(result.current.loc.search).toBe('?due=30&scope=all');
  expect(result.current.s.link('/documents')).toBe('/documents?scope=all');
  act(() => result.current.s.setScope('mine'));
  expect(result.current.loc.search).toBe('?due=30');
});

it('shows one switch on the pages it changes, once an entity is chosen', () => {
  withProfile();
  const { unmount } = render(<ScopeSwitch />, { wrapper: wrapper('/documents') });
  const group = screen.getByRole('radiogroup', { name: 'Which to show' });
  expect(screen.getByRole('radio', { name: 'Applies to me' })).toHaveAttribute('aria-checked', 'true');
  fireEvent.click(screen.getByRole('radio', { name: 'All' }));
  expect(screen.getByRole('radio', { name: 'All' })).toHaveAttribute('aria-checked', 'true');
  expect(group).toBeInTheDocument();
  expect(screen.queryByText('Show')).not.toBeInTheDocument(); // the group's name is for screen readers only
  unmount();

  render(<ScopeSwitch />, { wrapper: wrapper('/penalties') });
  expect(screen.queryByRole('radiogroup', { name: 'Which to show' })).not.toBeInTheDocument();
});

it('has no switch without a profile, and its links carry no scope', () => {
  render(<ScopeSwitch />, { wrapper: wrapper('/overview') });
  expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
  const { result } = renderHook(() => useScope(), { wrapper: wrapper('/overview?scope=all') });
  expect(result.current.scope).toBe('all');
  expect(result.current.link('/documents')).toBe('/documents');
});
