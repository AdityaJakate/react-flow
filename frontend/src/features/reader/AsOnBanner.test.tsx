import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import type { AsOn, Link } from '../../api/types';
import { AsOnAmendments, AsOnBanner } from './AsOnBanner';

const NOTE = 'Worked out from the dates we hold; it is not a record of what this site showed on that date.';
const link = (code: string, effectiveOn?: string): Link => ({ relation: 'Changed by', direction: 'in', code, type: 'Amendment', title: `Amendment ${code}`,
  issuedOn: '2026-01-01', status: 'In force', statusKind: 'IN_FORCE', effectiveOn });
const asOn = (a: Partial<AsOn> = {}): AsOn => ({ date: '2026-03-31', isToday: false, note: NOTE, amendmentsInForce: [], amendmentsNotYet: [], ...a });
const today = new Date(2026, 11, 26);

it('says which date is shown, how it was worked out, and goes back to today', () => {
  const onToday = vi.fn();
  render(<AsOnBanner asOn={asOn()} doc={{ issuedOn: '2025-11-28' }} onToday={onToday} today={today} />);
  const banner = screen.getByRole('region', { name: 'Date shown' });
  expect(within(banner).getByText('Showing the position as on 31 Mar 2026')).toBeInTheDocument();
  expect(within(banner).getByText(NOTE)).toBeInTheDocument();
  expect(within(banner).queryByText("Changes RBI hasn't issued yet can't show here.")).not.toBeInTheDocument();
  fireEvent.click(within(banner).getByRole('button', { name: 'Back to today' }));
  expect(onToday).toHaveBeenCalled();
});

it("says how the date was worked out even when an older server sends no note", () => {
  render(<AsOnBanner asOn={asOn({ note: '' })} doc={{ issuedOn: '2025-11-28' }} onToday={vi.fn()} today={today} />);
  expect(within(screen.getByRole('region', { name: 'Date shown' })).getByText(NOTE)).toBeInTheDocument();
});

it('warns for a future date and for a date before the document was issued', () => {
  const { rerender } = render(<AsOnBanner asOn={asOn({ date: '2027-04-01' })} doc={{ issuedOn: '2025-11-28' }} onToday={vi.fn()} today={today} />);
  expect(screen.getByText("Changes RBI hasn't issued yet can't show here.")).toBeInTheDocument();
  rerender(<AsOnBanner asOn={asOn({ date: '2025-03-31' })} doc={{ issuedOn: '2025-11-28' }} onToday={vi.fn()} today={today} />);
  expect(screen.getByText('Issued on 28 Nov 2025, after this date, so none of it was in force on 31 Mar 2025.')).toBeInTheDocument();
});

it('lists amendments in force and not yet, saying None for an empty list', () => {
  render(<MemoryRouter><AsOnAmendments asOn={asOn({ amendmentsNotYet: [link('a2', '2027-01-01'), link('a3')] })} /></MemoryRouter>);
  expect(screen.getByRole('heading', { name: 'In force on 31 Mar 2026 (0)' })).toBeInTheDocument();
  expect(screen.getByText('None')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Not yet in force on 31 Mar 2026 (2)' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Amendment a2' })).toHaveAttribute('href', '/documents/a2');
  expect(screen.getByText('In force from 1 Jan 2027')).toBeInTheDocument();
  expect(screen.getByText('Date not given')).toBeInTheDocument();
});
