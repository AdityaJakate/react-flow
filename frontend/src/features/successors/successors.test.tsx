import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { expect, it } from 'vitest';
import { SuccessorLine } from './SuccessorLine';
import { needsCode, successorPath, successorText } from './successors';

it('words each kind of successor', () => {
  expect(successorText({ kind: 'carried_into', code: 'FRM-021', title: 'Report frauds' })).toBe('Carried into FRM-021 (Report frauds)');
  expect(successorText({ kind: 'changed_in', code: 'FRM-021' })).toBe('Changed in FRM-021');
  expect(successorText({ kind: 'dropped_by_rbi', on: '2026-06-01' })).toBe('Dropped by RBI on 1 Jun 2026');
  expect(successorText({ kind: 'dropped_by_rbi' })).toBe('Dropped by RBI');
  expect(successorText({ kind: 'unknown' })).toBe("Where it went isn't known yet");
  expect(successorText({ kind: 'something_new', line: 'Moved to Annex II' })).toBe('Moved to Annex II');
  expect(successorText(null)).toBeUndefined();
  expect(needsCode('changed_in')).toBe(true);
  expect(needsCode('dropped_by_rbi')).toBe(false);
});

it('links the successor duty to its card on its document', () => {
  expect(successorPath({ code: 'FRM-021', documentCode: 'md-2' })).toBe('/documents/md-2?tab=obligations#ob-FRM-021');
  expect(successorPath({ code: 'FRM-021' })).toBeUndefined();
  render(<MemoryRouter><SuccessorLine successor={{ kind: 'carried_into', code: 'FRM-021', title: 'Report frauds', documentCode: 'md-2', documentTitle: 'Fraud Directions' }} /></MemoryRouter>);
  expect(screen.getByRole('link', { name: 'FRM-021' })).toHaveAttribute('href', '/documents/md-2?tab=obligations#ob-FRM-021');
  expect(screen.getByText(/^Carried into/)).toHaveTextContent('Carried into FRM-021 (Report frauds), Fraud Directions');
});

it('shows the code without a link when its document is not known', () => {
  render(<MemoryRouter><SuccessorLine successor={{ kind: 'changed_in', code: 'FRM-021' }} /></MemoryRouter>);
  expect(screen.queryByRole('link')).not.toBeInTheDocument();
  expect(screen.getByText(/^Changed in/)).toHaveTextContent('Changed in FRM-021');
});
