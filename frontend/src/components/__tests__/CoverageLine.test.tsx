import { render, screen } from '@testing-library/react';
import { CoverageLine, coverageOf } from '../CoverageLine';

it('says how much is written up for each type', () => {
  const { rerender, container } = render(<CoverageLine type={{ coverage: 'edited', loaded: true }} />);
  expect(screen.getByText('Edited data pack plus AI write-ups')).not.toHaveClass('badge');
  rerender(<CoverageLine type={{ coverage: 'ai_only', loaded: true }} />);
  expect(screen.getByText('AI write-ups only, not yet reviewed')).toHaveClass('badge-ai', 'badge-dashed');
  rerender(<CoverageLine type={{ coverage: 'none', loaded: false }} />);
  expect(screen.getByText('Not loaded yet')).toHaveClass('badge-neutral');
  rerender(<CoverageLine type={{ loaded: true }} />);
  expect(container).toBeEmptyDOMElement();
});

it('falls back to loaded when the server sends no coverage', () => {
  expect(coverageOf({ loaded: false })).toBe('none');
  expect(coverageOf({ loaded: true })).toBeUndefined();
});
