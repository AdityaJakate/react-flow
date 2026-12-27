import { render, screen } from '@testing-library/react';
import { IndependenceLine, independenceText, readOnText } from '../IndependenceLine';

it('says the site is independent, and when RBI text was read', () => {
  expect(independenceText('2026-12-22')).toBe("Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026. Always check RBI's own page before acting.");
  expect(independenceText()).toBe("Independent site, not affiliated with RBI. Always check RBI's own page before acting.");
  expect(readOnText()).toBe('');
});

it('renders the same words, with a link to RBI', () => {
  const { container, rerender } = render(<IndependenceLine readOn="2026-12-22" />);
  expect(container.textContent?.replace(" (opens RBI's website)", '')).toBe(independenceText('2026-12-22'));
  expect(screen.getByRole('link', { name: /RBI's own page/ })).toHaveAttribute('href', 'https://www.rbi.org.in');
  rerender(<IndependenceLine />);
  expect(container.textContent?.replace(" (opens RBI's website)", '')).toBe(independenceText());
});
