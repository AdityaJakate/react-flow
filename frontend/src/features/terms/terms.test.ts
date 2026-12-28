import { afterEach, expect, it } from 'vitest';
import { FULL_TERMS, SHORT_TERMS, TERMS_VERSION, markTermsSeen, termsSeen } from './terms';

afterEach(() => localStorage.clear());

it('remembers that this version of the short terms was shown', () => {
  expect(termsSeen()).toBe(false);
  markTermsSeen();
  expect(termsSeen()).toBe(true);
  // A new version shows them again.
  localStorage.setItem('rbi.termsSeen', '2025-01-01');
  expect(termsSeen()).toBe(false);
  expect(TERMS_VERSION).toMatch(/^\d{4}-\d{2}-\d{2}$/);
});

it("says RBI's text prevails, the reader decides, how corrections work, and that the site is independent", () => {
  const all = [...SHORT_TERMS, ...FULL_TERMS.flatMap((s) => [s.heading, ...s.paras])].join(' ');
  for (const words of ["RBI's own text prevails", 'You decide which duties apply', 'Looks wrong', 'independent of the Reserve Bank of India', '[AMOUNT]']) {
    expect(all).toContain(words);
  }
  expect(all.toLowerCase()).not.toMatch(/\b(verified|approved|compliant|accurate)\b/);
});
