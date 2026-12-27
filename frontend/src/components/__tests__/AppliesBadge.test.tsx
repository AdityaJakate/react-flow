import { render, screen } from '@testing-library/react';
import { AppliesBadge, MatchCallout, matchOf, matchRank, matchReasonText } from '../AppliesBadge';
import { matchReason } from '../../test/fixtures';

describe('AppliesBadge', () => {
  it('shows the three states, never a bare no', () => {
    const { rerender } = render(<AppliesBadge doc={{ applies: true, match: 'applies' }} />);
    expect(screen.getByText('Applies to you')).toHaveClass('badge-green');
    rerender(<AppliesBadge doc={{ applies: true, match: 'partly' }} />);
    expect(screen.getByText('Partly applies')).toBeInTheDocument();
    rerender(<AppliesBadge doc={{ applies: false, match: 'not_matched' }} />);
    expect(screen.getByText('Not matched by your answers: check')).toHaveClass('badge-dashed');
  });

  it('reads the match from applies when the server sends no match', () => {
    expect(matchOf({ applies: true })).toBe('applies');
    expect(matchOf({ applies: false })).toBe('not_matched');
    expect([matchRank({ applies: false }), matchRank({ applies: true, match: 'partly' }), matchRank({ applies: true })]).toEqual([2, 1, 0]);
  });
});

describe('matchReasonText', () => {
  it('words a matched condition and a failed one', () => {
    expect(matchReasonText(matchReason())).toBe('Matched on What you do: Gold loans.');
    expect(matchReasonText(matchReason({ attr: 'layer', question: 'Layer', yourAnswer: 'Base Layer', ruleNeeds: 'One of: Middle Layer, Upper Layer', met: false })))
      .toBe('Layer: you answered Base Layer. The rule needs One of: Middle Layer, Upper Layer.');
  });

  it('says when a question was not answered, and whose rule failed', () => {
    expect(matchReasonText(matchReason({ yourAnswer: undefined, ruleNeeds: 'Includes: Digital lending', met: false, scope: 'chapter' })))
      .toBe("What you do: you didn't answer. Some chapters need Includes: Digital lending.");
  });
});

describe('MatchCallout', () => {
  it('lists why a document may not apply', () => {
    render(<MatchCallout doc={{ applies: false, match: 'not_matched', reason: "Not matched by your answers. Check RBI's page if you are unsure.",
      matchReasons: [matchReason({ yourAnswer: 'Gold loans', ruleNeeds: 'Includes: Digital lending', met: false })] }} />);
    expect(screen.getByText('Why it may not apply to you')).toBeInTheDocument();
    expect(screen.getByText(/Check RBI's page if you are unsure/)).toBeInTheDocument();
    expect(screen.getByRole('listitem')).toHaveTextContent('What you do: you answered Gold loans. The rule needs Includes: Digital lending.');
  });

  it('renders nothing with no reason at all', () => {
    const { container } = render(<MatchCallout doc={{ applies: true }} />);
    expect(container).toBeEmptyDOMElement();
  });
});
