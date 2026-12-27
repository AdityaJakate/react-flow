import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { GateLine } from '../GateLine';

const unmet = { met: false, reasons: ['55.7% of duties have no due date yet (target under 5%).'], line: 'This register is still being checked: 55.7% of duties have no due date yet.' };
const met = { met: true, reasons: [], line: 'Every check on this register is met.' };

it('shows an unmet gate as a banner, a met one as a quiet line', () => {
  const { container, rerender } = render(<GateLine gate={unmet} />);
  expect(screen.getByText(unmet.line)).toHaveClass('banner');
  rerender(<GateLine gate={met} />);
  expect(screen.getByText(met.line)).toHaveClass('muted');
  rerender(<GateLine gate={met} onlyUnmet />);
  expect(container).toBeEmptyDOMElement();
  rerender(<GateLine />);
  expect(container).toBeEmptyDOMElement();
});
