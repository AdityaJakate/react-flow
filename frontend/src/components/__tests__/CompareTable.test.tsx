import { render, screen } from '@testing-library/react';
import { CompareTable, compareTone, expectsText } from '../CompareTable';

it('shows old and new text, and says where stored text is missing', () => {
  render(<CompareTable oldLabel="Before" newLabel="From 1 Apr 2027" missing={(r) => `Read paragraph ${r.para}`}
    rows={[{ para: '3', kind: 'Rewritten', oldText: 'old words', newText: 'new words' },
           { para: '19', kind: 'Rewritten', newText: 'only new' },
           { para: '20', kind: 'Added', newText: 'added words' }]} />);
  expect(screen.getByText('old words')).toHaveClass('old');
  expect(screen.getByText('new words')).toHaveAttribute('data-label', 'From 1 Apr 2027');
  expect(screen.getByText('Read paragraph 19')).toBeInTheDocument();
  expect(screen.queryByText('Read paragraph 20')).not.toBeInTheDocument();
});

it('expects no old text for an added paragraph and no new text for a removed one', () => {
  expect(expectsText({ para: '1', kind: 'Added' }, 'old')).toBe(false);
  expect(expectsText({ para: '1', kind: 'Removed' }, 'new')).toBe(false);
  expect(expectsText({ para: '1', kind: 'Rewritten' }, 'old')).toBe(true);
  expect(compareTone('Removed')).toBe('red');
  expect(compareTone('Same')).toBe('neutral');
});
