import { render, screen } from '@testing-library/react';
import { addressText, DutyFootLine, isAiUnchecked, SourceTag, sourceTagText } from '../SourceTag';

it.each([
  [{ kind: 'RBI_TEXT' as const }, 'RBI text'],
  [{ kind: 'AI_UNCHECKED' as const }, 'AI draft · not checked'],
  [{ kind: 'AUTO_CHECKED' as const }, 'Passed automatic checks · not read by a person'],
  [{ kind: 'OUR_MAPPING' as const }, 'Our mapping'],
  [{ kind: 'REVIEWED' as const }, 'Checked by an editor'],
  [{ kind: 'REVIEWED' as const, reviewedBy: 'priya', reviewedAt: '2026-12-12T06:30:00Z', address: 'Para 5.2(b)' }, 'Checked by an editor · 12 Dec 2026 · para 5.2(b)'],
  [{ kind: 'REVIEWED' as const, reviewedAt: '2026-12-20T06:30:00Z' }, 'Checked by an editor · 20 Dec 2026'],
  [{ kind: 'REVIEWED' as const, reviewedBy: 'priya@example.com', address: 'Ch IV, 2(1)(b)' }, 'Checked by an editor · Ch IV, 2(1)(b)'],
])('words %o as "%s"', (tag, text) => {
  expect(sourceTagText(tag)).toBe(text);
});

it('never names a person or claims more than was done', () => {
  const kinds = ['RBI_TEXT', 'AI_UNCHECKED', 'AUTO_CHECKED', 'REVIEWED', 'OUR_MAPPING'] as const;
  for (const kind of kinds) {
    const text = sourceTagText({ kind, reviewedBy: 'priya', reviewedAt: '2026-12-12T06:30:00Z', address: '5' });
    expect(text).not.toMatch(/verified|approved|compliant|accurate|priya/i);
  }
});

it('words a clause address as the label shows it', () => {
  expect(addressText('5.2(b)')).toBe('para 5.2(b)');
  expect(addressText('Para 5.1')).toBe('para 5.1');
  expect(addressText('Ch IV, 2(1)(b)')).toBe('Ch IV, 2(1)(b)');
  expect(addressText(' ')).toBeUndefined();
  expect(addressText()).toBeUndefined();
});

it('marks an AI draft with a dashed teal pill, and the words say it too', () => {
  render(<SourceTag tag={{ kind: 'AI_UNCHECKED' }} />);
  expect(screen.getByText('AI draft · not checked')).toHaveClass('badge-ai', 'badge-dashed', 'badge-pill');
});

it('marks a duty that passed the automatic checks in green, not teal, with a check-circle', () => {
  const { container } = render(<SourceTag tag={{ kind: 'AUTO_CHECKED' }} />);
  const tag = screen.getByText('Passed automatic checks · not read by a person');
  expect(tag).toHaveClass('badge-green', 'badge-pill');
  expect(tag).not.toHaveClass('badge-ai');
  expect(tag).not.toHaveClass('badge-dashed');
  expect(container.querySelector('svg path')?.getAttribute('d')).toMatch(/^M12 21a9 9/);
});

it('marks an editor-checked text with a solid teal pill', () => {
  render(<SourceTag tag={{ kind: 'REVIEWED' }} />);
  const tag = screen.getByText('Checked by an editor');
  expect(tag).toHaveClass('badge-ai');
  expect(tag).not.toHaveClass('badge-dashed');
});

it('words and draws a kind it does not know as an AI draft, never as more', () => {
  const tag = { kind: 'SOMETHING_NEW' } as unknown as Parameters<typeof sourceTagText>[0];
  expect(sourceTagText(tag)).toBe('AI draft · not checked');
  render(<SourceTag tag={tag} />);
  expect(screen.getByText('AI draft · not checked')).toHaveClass('badge-ai', 'badge-dashed');
});

it('shows nothing without a tag', () => {
  const { container } = render(<SourceTag />);
  expect(container).toBeEmptyDOMElement();
});

it('knows which items are unchecked AI; one that passed the automatic checks is not', () => {
  expect(isAiUnchecked({ sourceTag: { kind: 'AI_UNCHECKED' } })).toBe(true);
  expect(isAiUnchecked({ sourceTag: { kind: 'AUTO_CHECKED' } })).toBe(false);
  expect(isAiUnchecked({ sourceTag: { kind: 'REVIEWED' } })).toBe(false);
  expect(isAiUnchecked({})).toBe(false);
});

it("says under a duty that RBI's text prevails", () => {
  render(<DutyFootLine />);
  expect(screen.getByText("RBI's text prevails. Reading aid, not legal advice.")).toBeInTheDocument();
});

it('marks a line that waits for a second editor in amber, edited or checked once', () => {
  expect(sourceTagText({ kind: 'SECOND_CHECK_PENDING' })).toBe('Edited, second check pending');
  expect(sourceTagText({ kind: 'SECOND_CHECK_PENDING', secondCheckReason: 'high_risk_edit' })).toBe('Edited, second check pending');
  expect(sourceTagText({ kind: 'SECOND_CHECK_PENDING', secondCheckReason: 'high_risk_accept' })).toBe('Checked once, second check pending');
  render(<SourceTag tag={{ kind: 'SECOND_CHECK_PENDING' }} />);
  const tag = screen.getByText('Edited, second check pending');
  expect(tag).toHaveClass('badge-amber');
  expect(tag).toHaveClass('badge-dashed');
  expect(tag).not.toHaveClass('badge-ai');
});
