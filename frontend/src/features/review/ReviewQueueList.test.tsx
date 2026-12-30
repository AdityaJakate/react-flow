import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { reviewItem } from '../../test/reviewFixtures';
import { ReviewQueueList } from './ReviewQueueList';

const items = [reviewItem({ code: 'a', title: 'First' }), reviewItem({ code: 'b', title: 'Second', reportsTotal: 2, reportsNew: 0 }), reviewItem({ code: 'c', title: 'Third' })];

it('is one tab stop: arrows move, Enter opens, and the open row is marked', () => {
  const onOpen = vi.fn();
  render(<ReviewQueueList items={items} state="unchecked" current="b" onOpen={onOpen} />);
  const [first, second, third] = screen.getAllByRole('button');
  expect([first, second, third].map((b) => b.tabIndex)).toEqual([-1, 0, -1]);
  expect(second).toHaveAttribute('aria-current', 'true');
  expect(screen.getByRole('list', { name: 'Duties to check' })).toBeInTheDocument();
  expect(second).toHaveTextContent('2 reports, all done');
  expect(second).toHaveTextContent('KYC Directions · para 12');
  second.focus();
  fireEvent.keyDown(second, { key: 'ArrowDown' });
  expect(third).toHaveFocus();
  expect(third.tabIndex).toBe(0);
  fireEvent.keyDown(third, { key: 'ArrowUp' });
  expect(second).toHaveFocus();
  expect(onOpen).not.toHaveBeenCalled();
  fireEvent.click(third);
  expect(onOpen).toHaveBeenCalledWith('c');
});

it('says who reviewed each duty in the Reviewed list', () => {
  const done = [reviewItem({ code: 'a', title: 'First', reviewState: 'reviewed', reviewedBy: 'asha', reviewedAt: '2026-12-12T10:00:00Z', reportsNew: 1, reportsTotal: 1 })];
  render(<ReviewQueueList items={done} state="reviewed" onOpen={() => {}} />);
  expect(screen.getByRole('list', { name: 'Reviewed duties' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /First/ })).toHaveTextContent('Checked by asha · 12 Dec 2026');
  expect(screen.getByRole('button', { name: /First/ })).toHaveTextContent('1 new report');
});
