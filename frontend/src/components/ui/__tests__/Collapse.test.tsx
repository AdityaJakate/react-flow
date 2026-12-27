import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { StatCard } from '../Card';
import { Collapse } from '../Collapse';

it('opens and closes by itself, as a named section with a heading', () => {
  render(<Collapse title="Due soon" count={2}><p>Body</p></Collapse>);
  expect(screen.getByRole('region', { name: /Due soon/ })).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 2, name: /Due soon/ })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /Due soon/ }));
  expect(screen.queryByText('Body')).not.toBeInTheDocument();
});

it('follows its parent when controlled, with a heading the keyboard can be moved to', () => {
  const onOpenChange = vi.fn();
  const { rerender } = render(<Collapse title="Chapter I" open={false} onOpenChange={onOpenChange} headingId="chapter-c1" level={3}><p>Text</p></Collapse>);
  expect(screen.queryByText('Text')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /Chapter I/ }));
  expect(onOpenChange).toHaveBeenCalledWith(true);
  expect(screen.queryByText('Text')).not.toBeInTheDocument();
  rerender(<Collapse title="Chapter I" open onOpenChange={onOpenChange} headingId="chapter-c1" level={3}><p>Text</p></Collapse>);
  expect(screen.getByText('Text')).toBeInTheDocument();
  const heading = screen.getByRole('heading', { level: 3 });
  expect(heading).toHaveAttribute('id', 'chapter-c1');
  expect(heading).toHaveAttribute('tabindex', '-1');
});

it('makes a stat card a real link when it leads somewhere', () => {
  render(<MemoryRouter><StatCard label="Due in the next 30 days" value={4} hint="Next: 7 Jan 2027" to="/obligations?due=30" /><StatCard label="Plain" value={1} /></MemoryRouter>);
  expect(screen.getByRole('link', { name: /Due in the next 30 days 4 Next: 7 Jan 2027/ })).toHaveAttribute('href', '/obligations?due=30');
  expect(screen.queryByRole('link', { name: /Plain/ })).not.toBeInTheDocument();
  expect(screen.queryByRole('button')).not.toBeInTheDocument();
});
