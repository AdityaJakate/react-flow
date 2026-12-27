import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { expect, it } from 'vitest';
import { patchParams, useUrlState } from './useUrlState';

it('sets and removes keys and keeps the others', () => {
  const next = patchParams(new URLSearchParams('scope=all&due=30'), { due: undefined, type: 'return', who: '' });
  expect(next.toString()).toBe('scope=all&type=return');
});

it('changes several keys in one step', () => {
  const wrapper = ({ children }: { children: ReactNode }) => <MemoryRouter initialEntries={['/obligations?scope=all&due=30&who=cco']}>{children}</MemoryRouter>;
  const { result } = renderHook(() => ({ url: useUrlState(), location: useLocation() }), { wrapper });
  expect(result.current.url.get('due')).toBe('30');
  act(() => result.current.url.set({ due: undefined, who: undefined, penalised: '1' }));
  expect(result.current.location.search).toBe('?scope=all&penalised=1');
});
