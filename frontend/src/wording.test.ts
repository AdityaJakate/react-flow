import { expect, it } from 'vitest';

// Every source file, as text. The footer's one line is the only place that tells readers to check before acting.
const sources = import.meta.glob(['./**/*.{ts,tsx}', '!./**/*.test.{ts,tsx}', '!./test/**'], { query: '?raw', import: 'default', eager: true }) as Record<string, string>;
const FOOTER = './components/IndependenceLine.tsx';

it('reads the source files', () => {
  expect(Object.keys(sources)).toContain(FOOTER);
  expect(Object.keys(sources).length).toBeGreaterThan(50);
});

it.each(['before acting', 'before you rely'])('says "%s" only in the footer line', (phrase) => {
  const found = Object.entries(sources).filter(([path, text]) => path !== FOOTER && text.toLowerCase().includes(phrase)).map(([path]) => path);
  expect(found).toEqual([]);
});
