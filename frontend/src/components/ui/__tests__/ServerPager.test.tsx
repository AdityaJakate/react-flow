import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { ServerPager } from '../ServerPager';

it('pages a list the server pages, and hides with one page', () => {
  const onPage = vi.fn();
  const { rerender } = render(<ServerPager page={0} total={45} size={20} onPage={onPage} />);
  expect(screen.getByText('Page 1 of 3')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Next' }));
  expect(onPage).toHaveBeenCalledWith(1);
  rerender(<ServerPager page={0} total={20} size={20} onPage={onPage} />);
  expect(screen.queryByText(/^Page/)).not.toBeInTheDocument();
});
