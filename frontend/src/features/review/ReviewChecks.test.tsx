import { render, screen, within } from '@testing-library/react';
import { expect, it } from 'vitest';
import { CheckRow, MarkedText } from './ReviewChecks';

it('lists the checks as chips whose words say how each went', () => {
  render(<CheckRow checks={{ sentenceFound: true, factsMatch: false, meaningKept: false, dueRead: true,
    mismatchedFacts: ['21 days'], problems: ['Meaning word dropped: provided that', 'Plain line is longer than the sentence'] }} />);
  const list = screen.getByRole('list', { name: 'Automatic checks' });
  const chips = within(list).getAllByRole('listitem').map((li) => li.textContent);
  expect(chips).toEqual(['Exact sentence found', "Numbers and dates don't match: 21 days", 'Meaning word dropped: provided that', 'Due rule read']);
  expect(within(list).getByText('Exact sentence found')).toHaveClass('badge-green');
  expect(within(list).getByText("Numbers and dates don't match: 21 days")).toHaveClass('badge-amber');
  expect(screen.getByText('Plain line is longer than the sentence')).toBeInTheDocument();
});

it("says the checks can't run when RBI's text isn't stored", () => {
  render(<CheckRow checks={{ sentenceFound: null, factsMatch: null, meaningKept: null, dueRead: null, problems: [] }} />);
  expect(screen.getByText("Can't check: RBI's text isn't stored")).toHaveClass('badge-neutral');
});

it('shows nothing for a server that sends no checks', () => {
  const { container } = render(<CheckRow />);
  expect(container).toBeEmptyDOMElement();
});

it('marks the quoted sentence once and the meaning words in it', () => {
  const text = 'Scope. Every NBFC shall report frauds. Provided that small ones may wait.';
  const { container } = render(<MarkedText text={text} quote={[7, 38]} />);
  expect(container).toHaveTextContent(text);
  const quoted = container.querySelectorAll('mark.quote-span');
  expect(quoted).toHaveLength(1);
  expect(quoted[0]).toHaveTextContent('Every NBFC shall report frauds.');
  expect([...container.querySelectorAll('mark.meaning-word')].map((m) => m.textContent)).toEqual(['shall', 'Provided that', 'may']);
});
