import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it } from 'vitest';
import { WhoItCoversFact, WhoItCoversLine, whoItCoversLine } from '../WhoItCovers';

it('words whose rule it is', () => {
  expect(whoItCoversLine('inherited')).toBe('Who it covers: inherited from the document');
  expect(whoItCoversLine('editor')).toBe('Who it covers: set by an editor');
});

it('shows nothing when an older server leaves it out', () => {
  const { container } = render(<WhoItCoversLine />);
  expect(container).toBeEmptyDOMElement();
});

it('links an inherited rule to the document, where the reason sits', () => {
  render(<MemoryRouter><WhoItCoversFact from="inherited" documentLink="/documents/md-1" /></MemoryRouter>);
  expect(screen.getByText('Inherited from the document')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /See why/ })).toHaveAttribute('href', '/documents/md-1');
});
