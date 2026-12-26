import { render, screen } from '@testing-library/react';
import { isAiUnchecked, SourceTag, sourceTagText } from '../SourceTag';

it.each([
  [{ kind: 'RBI_TEXT' as const }, 'RBI text'],
  [{ kind: 'AI_UNCHECKED' as const }, 'AI, not checked'],
  [{ kind: 'OUR_MAPPING' as const }, 'Our mapping'],
  [{ kind: 'REVIEWED' as const }, 'Reviewed by an editor'],
  [{ kind: 'REVIEWED' as const, reviewedBy: 'priya', reviewedAt: '2026-12-20T06:30:00Z' }, 'Reviewed by priya on 20 Dec 2026'],
  [{ kind: 'REVIEWED' as const, reviewedBy: 'priya@example.com' }, 'Reviewed by priya'],
])('words %o as "%s"', (tag, text) => {
  expect(sourceTagText(tag)).toBe(text);
});

it('marks unchecked AI with a dashed teal pill, and the words say it too', () => {
  render(<SourceTag tag={{ kind: 'AI_UNCHECKED' }} />);
  expect(screen.getByText('AI, not checked')).toHaveClass('badge-ai', 'badge-dashed', 'badge-pill');
});

it('marks a reviewed text with a solid teal pill', () => {
  render(<SourceTag tag={{ kind: 'REVIEWED' }} />);
  const tag = screen.getByText('Reviewed by an editor');
  expect(tag).toHaveClass('badge-ai');
  expect(tag).not.toHaveClass('badge-dashed');
});

it('shows nothing without a tag', () => {
  const { container } = render(<SourceTag />);
  expect(container).toBeEmptyDOMElement();
});

it('knows which items are unchecked AI', () => {
  expect(isAiUnchecked({ sourceTag: { kind: 'AI_UNCHECKED' } })).toBe(true);
  expect(isAiUnchecked({ sourceTag: { kind: 'REVIEWED' } })).toBe(false);
  expect(isAiUnchecked({})).toBe(false);
});
