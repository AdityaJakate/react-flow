import { screen, within } from '@testing-library/react';
import { expect, it } from 'vitest';
import { renderPage } from '../test/render';
import { TermsPage } from './TermsPage';

it('shows the full terms in their numbered sections, with the version and the draft note', () => {
  renderPage(<TermsPage />, { path: '/terms' });
  expect(screen.getByRole('heading', { name: 'RBI Simplify: terms of use', level: 1 })).toBeInTheDocument();
  expect(screen.getByText(/^Version 2026-12-28\./)).toBeInTheDocument();
  expect(screen.getByRole('note')).toHaveTextContent('[AMOUNT] below is a placeholder to be set');
  const headings = screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent);
  expect(headings).toEqual(['1. A reading aid, not the rules', '2. How lines are labelled', '3. You decide what applies to you', '4. Corrections',
    '5. Our liability', '6. Independent of RBI', '7. Changes to these terms']);
  expect(screen.getByText("RBI's text prevails").tagName).toBe('STRONG');
  const labels = screen.getByRole('list');
  expect(within(labels).getAllByRole('listitem')).toHaveLength(4);
});
