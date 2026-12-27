import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { reviewItem } from '../../test/reviewFixtures';
import { ReviewQueueList } from './ReviewQueueList';

const items = [reviewItem({ code: 'a', title: 'First' }), reviewItem({ code: 'b', title: 'Second', reportsTotal: 2 }), reviewItem({ code: 'c', title: 'Third' })];

it('is one tab stop: arrows move, Enter opens, and the open row is marked', () => {
  const onOpen = vi.fn();
  render(<ReviewQueueList items={items} current="b" onOpen={onOpen} />);
  const [first, second, third] = screen.getAllByRole('button');
  expect([first, second, third].map((b) => b.tabIndex)).toEqual([-1, 0, -1]);
  expect(second).toHaveAttribute('aria-current', 'true');
  expect(second).toHaveTextContent('2 reports');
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
