import { renderHook } from '@testing-library/react';
import { expect, it } from 'vitest';
import { shortenTitle, usePageTitle } from './usePageTitle';

it('sets the tab title with the site name, and leaves it while there is none', () => {
  document.title = 'Before';
  const { rerender } = renderHook(({ t }: { t?: string }) => usePageTitle(t), { initialProps: { t: undefined as string | undefined } });
  expect(document.title).toBe('Before');
  rerender({ t: 'Obligations' });
  expect(document.title).toBe('Obligations · RBI Simplify');
});

it('cuts a long title at a word, with an ellipsis', () => {
  expect(shortenTitle('KYC Directions')).toBe('KYC Directions');
  const long = 'Reserve Bank of India (Non-Banking Financial Companies – Scale Based Regulation) Directions, 2026';
  const short = shortenTitle(long);
  expect(short.length).toBeLessThanOrEqual(60);
  expect(short).toBe('Reserve Bank of India (Non-Banking Financial Companies…');
  expect(shortenTitle('x'.repeat(80))).toBe(`${'x'.repeat(59)}…`);
});
