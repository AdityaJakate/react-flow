import { screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { renderPage } from '../test/render';
import { TermsPage } from './TermsPage';

it('shows the full terms in sections', () => {
  renderPage(<TermsPage />, { path: '/terms' });
  expect(screen.getByRole('heading', { name: 'Terms of use', level: 1 })).toBeInTheDocument();
  for (const h of ['What RBI Simplify is', "RBI's text prevails", 'You decide what applies', 'Corrections', 'Liability', 'Independence']) {
    expect(screen.getByRole('heading', { name: h })).toBeInTheDocument();
  }
});
