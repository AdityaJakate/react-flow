import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { NotInRegisterBanner } from '../NotInRegisterBanner';

const show = (doc: Parameters<typeof NotInRegisterBanner>[0]['doc']) => render(<MemoryRouter><NotInRegisterBanner doc={doc} /></MemoryRouter>);

it('explains why a withdrawn document\'s duties are not in the register', () => {
  show({ live: false, status: 'Withdrawn', statusKind: 'WITHDRAWN' });
  expect(screen.getByText('This document is withdrawn. These duties no longer apply and are not in your register.')).toBeInTheDocument();
});

it('points to the document that superseded it', () => {
  show({ live: false, status: 'Superseded', statusKind: 'SUPERSEDED', endedBy: { code: 'mc-2', title: 'Master Circular 2024', issuedOn: '2024-04-01' } });
  expect(screen.getByRole('link', { name: 'Master Circular 2024' })).toHaveAttribute('href', '/documents/mc-2');
});

it('says a draft is not in force', () => {
  show({ live: false, status: 'Draft', statusKind: 'DRAFT' });
  expect(screen.getByText(/This is a draft/)).toBeInTheDocument();
});

it('says nothing for a document in force', () => {
  const { container } = show({ live: true, status: 'In force', statusKind: 'IN_FORCE' });
  expect(container).toBeEmptyDOMElement();
});
