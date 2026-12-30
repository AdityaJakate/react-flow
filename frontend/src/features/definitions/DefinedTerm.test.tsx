import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { DefinedTerm, DependsOn, TermText } from './DefinedTerm';

const BOARD = { term: 'Board', address: 'Ch I, 3(1)(iv)', text: 'Board means the Board of Directors of the regulated entity.' };

it('is a real button that opens the definition beside it and says so', () => {
  render(<p>Its <DefinedTerm term={BOARD} /> shall act.</p>);
  const button = screen.getByRole('button', { name: "Board: show RBI's definition" });
  expect(button).toHaveAttribute('aria-expanded', 'false');
  fireEvent.click(button);
  expect(button).toHaveAttribute('aria-expanded', 'true');
  const popover = screen.getByRole('group', { name: 'Definition of Board' });
  expect(button).toHaveAttribute('aria-controls', popover.id);
  expect(popover).toHaveTextContent("RBI's definition, Ch I, 3(1)(iv)");
  expect(popover).toHaveTextContent('Board: Board means the Board of Directors of the regulated entity.');
});

it('closes on Escape and gives the keyboard back to the term', () => {
  render(<p><DefinedTerm term={BOARD} /></p>);
  const button = screen.getByRole('button', { name: /Board/ });
  button.focus();
  fireEvent.click(button);
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.queryByRole('group', { name: 'Definition of Board' })).not.toBeInTheDocument();
  expect(button).toHaveFocus();
});

it('closes on Close, and on a press outside without moving the keyboard', () => {
  render(<div><p><DefinedTerm term={BOARD} /></p><p>Elsewhere</p></div>);
  const button = screen.getByRole('button', { name: /Board/ });
  fireEvent.click(button);
  fireEvent.click(screen.getByRole('button', { name: 'Close' }));
  expect(screen.queryByRole('group')).not.toBeInTheDocument();
  expect(button).toHaveFocus();
  fireEvent.click(button);
  fireEvent.mouseDown(screen.getByText('Elsewhere'));
  expect(screen.queryByRole('group')).not.toBeInTheDocument();
});

it('marks the terms in a run of RBI text, keeping the words as RBI wrote them', () => {
  render(<p><TermText text="The Boards shall meet." terms={[BOARD]} /></p>);
  expect(screen.getByRole('button', { name: "Boards: show RBI's definition" })).toHaveTextContent('Boards');
  expect(screen.getByText(/shall meet/).closest('p')).toHaveTextContent('The Boards shall meet.');
});

it('lists the terms a duty depends on, each opening its definition', () => {
  render(<DependsOn terms={[BOARD, { term: 'NBFC', text: 'NBFC means …' }]} />);
  const list = screen.getByRole('list', { name: 'Defined terms this duty depends on' });
  expect(list).toHaveTextContent('BoardNBFC');
  expect(screen.getByText('Depends on:')).toBeInTheDocument();
});

it('shows nothing without terms', () => {
  const { container } = render(<DependsOn terms={[]} />);
  expect(container).toBeEmptyDOMElement();
});
