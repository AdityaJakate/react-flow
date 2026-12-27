import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { SupersessionTrail } from '../SupersessionTrail';

const today = new Date(2026, 11, 26);
const next = { code: 'mc-2', title: 'Master Circular 2024', issuedOn: '2024-04-01' };
const show = (doc: Parameters<typeof SupersessionTrail>[0]['doc']) =>
  render(<MemoryRouter><SupersessionTrail doc={doc} today={today} /></MemoryRouter>);

it('names the document that superseded it, and when', () => {
  show({ statusKind: 'SUPERSEDED', live: false, endedBy: next, endedOn: '2024-04-01' });
  expect(screen.getByText(/^Superseded by/).textContent).toBe('Superseded by Master Circular 2024 on 1 Apr 2024.');
  expect(screen.getByRole('link', { name: 'Master Circular 2024' })).toHaveAttribute('href', '/documents/mc-2');
});

it('says repealed, and leaves out a date it does not know', () => {
  show({ statusKind: 'REPEALED', live: false, endedBy: next });
  expect(screen.getByText(/^Repealed by/).textContent).toBe('Repealed by Master Circular 2024.');
});

it('points to RBI\'s list for a withdrawn circular', () => {
  show({ statusKind: 'WITHDRAWN', live: false, endedNote: "On RBI's list of withdrawn circulars",
         endedSourceUrl: 'https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx' });
  expect(screen.getByText(/^Withdrawn/).textContent).toBe("Withdrawn: on RBI's list of withdrawn circulars. See RBI's list (opens RBI's website)");
  const link = screen.getByRole('link', { name: /See RBI's list/ });
  expect(link).toHaveAttribute('target', '_blank');
  expect(link).toHaveAttribute('rel', 'noopener noreferrer');
});

it('says nothing for a document in force', () => {
  const { container } = show({ statusKind: 'IN_FORCE', live: true });
  expect(container).toBeEmptyDOMElement();
});

it('says when a document in force will end', () => {
  show({ statusKind: 'AMENDED', live: true, endedOn: '2027-04-01', endedBy: next });
  expect(screen.getByText(/^Ends on/).textContent).toBe('Ends on 1 Apr 2027 under Master Circular 2024.');
});
