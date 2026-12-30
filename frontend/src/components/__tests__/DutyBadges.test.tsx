import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import {
  ClassifiedBy, DUTY_TYPE_LABEL, DutyTypeBadge, FUNCTION_LABEL, FunctionChips, PenalisedThemeBadge, classifiedByText, functionOptionLabel,
} from '../DutyBadges';

it('names each duty type in a neutral, rectangular badge', () => {
  render(<DutyTypeBadge type="board_approval" />);
  const badge = screen.getByText('Board approval');
  expect(badge).toHaveClass('badge', 'badge-neutral');
  expect(badge).not.toHaveClass('badge-pill');
  expect(Object.values(DUTY_TYPE_LABEL)).toEqual(['Policy', 'Return', 'Disclosure', 'Board approval', 'Process', 'Prohibition', 'Records']);
});

it('shows nothing for a missing type, and the raw value for one it does not know', () => {
  const { container, rerender } = render(<DutyTypeBadge />);
  expect(container).toBeEmptyDOMElement();
  rerender(<DutyTypeBadge type="licence" />);
  expect(screen.getByText('licence')).toBeInTheDocument();
});

it('shows short function names, with the full names for screen readers, in the stored order', () => {
  const { container } = render(<FunctionChips functions={['cco', 'acb', 'board']} />);
  const chips = container.querySelectorAll('.badge');
  expect(Array.from(chips).map((c) => c.textContent)).toEqual(['CCOChief Compliance Officer', 'ACBAudit Committee of the Board', 'Board']);
  expect(screen.getByText('CCO').tagName).toBe('ABBR');
  expect(screen.getByText('CCO')).toHaveAttribute('title', 'Chief Compliance Officer');
  expect(screen.getByText('CCO')).toHaveAttribute('aria-hidden');
  expect(screen.getByText('Chief Compliance Officer')).toHaveClass('sr-only');
});

it('says when no function is named, only where asked', () => {
  const { container, rerender } = render(<FunctionChips functions={[]} />);
  expect(container).toBeEmptyDOMElement();
  rerender(<FunctionChips functions={[]} emptyText />);
  expect(screen.getByText('No function named')).toHaveClass('sr-only');
  expect(screen.getByText('–')).toHaveAttribute('aria-hidden');
});

it('marks a penalised theme as our mapping, never as RBI text', () => {
  const { container, rerender } = render(<PenalisedThemeBadge />);
  const badge = container.querySelector('.badge')!;
  expect(badge).toHaveClass('badge-purple', 'badge-pill');
  expect(badge).toHaveTextContent('Our mapping: RBI has penalised this theme');
  expect(screen.getByText('Our mapping:', { exact: false })).toHaveClass('sr-only');
  rerender(<PenalisedThemeBadge show={false} />);
  expect(container).toBeEmptyDOMElement();
});

it('says who sorted the duty, as a quiet line', () => {
  expect(classifiedByText('rules')).toBe('Sorted by our keyword rules, not checked');
  expect(classifiedByText('ai')).toBe('Sorted by AI · not checked');
  expect(classifiedByText('editor')).toBe('Set by an editor');
  expect(classifiedByText(undefined)).toBeUndefined();
  render(<ClassifiedBy by="ai" />);
  expect(screen.getByText('Sorted by AI · not checked')).toHaveClass('small', 'muted');
});

it('lists functions with their full names in filters', () => {
  expect(functionOptionLabel('acb')).toBe('Audit Committee of the Board (ACB)');
  expect(functionOptionLabel('board')).toBe('Board');
  expect(Object.keys(FUNCTION_LABEL)).toHaveLength(11);
});
