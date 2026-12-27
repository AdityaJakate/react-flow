import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import type { LinkedFaq } from '../../api/types';
import { DocumentFaqs, FaqList } from './FaqList';

const faq = (id: number, kind: LinkedFaq['link']['kind'] = 'rbi_cites'): LinkedFaq => ({
  id, no: String(id), question: `Question ${id}?`, answer: 'First part.\n\nSecond part.',
  faq: { externalId: '179', title: 'Asset Reconstruction Companies', url: 'https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179', issuedOn: '2026-09-11', readOn: '2026-12-26' },
  link: { kind, label: kind === 'rbi_cites' ? 'RBI text' : 'Our mapping', matchedOn: `Matched ${id}` },
});

it("opens RBI's answer from the question, with where it came from", () => {
  render(<FaqList faqs={[faq(1)]} />);
  const button = screen.getByRole('button', { name: 'RBI FAQ: Question 1?' });
  expect(button).toHaveAttribute('aria-expanded', 'false');
  const answer = document.getElementById(button.getAttribute('aria-controls')!)!;
  expect(answer).not.toBeVisible();
  fireEvent.click(button);
  expect(button).toHaveAttribute('aria-expanded', 'true');
  expect(answer).toBeVisible();
  expect(answer.querySelector('.faq-text')!.textContent).toBe('First part.\n\nSecond part.');
  expect(screen.getByRole('link', { name: /From RBI's FAQs on Asset Reconstruction Companies, issued 11 Sep 2026, read on 26 Dec 2026/ }))
    .toHaveAttribute('href', 'https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179');
  expect(screen.getByText('RBI text')).toBeInTheDocument();
});

it('tags topic links as our mapping, and shows two before the rest', () => {
  render(<FaqList faqs={[faq(1), faq(2, 'our_mapping'), faq(3), faq(4)]} />);
  expect(screen.getAllByRole('button', { name: /^RBI FAQ/ })).toHaveLength(2);
  expect(screen.getByText('Our mapping')).toBeInTheDocument();
  expect(screen.getByText('linked by topic')).toHaveClass('sr-only');
  fireEvent.click(screen.getByRole('button', { name: '2 more RBI FAQs' }));
  expect(screen.getAllByRole('button', { name: /^RBI FAQ/ })).toHaveLength(4);
  expect(screen.getByRole('button', { name: 'RBI FAQ: Question 3?' })).toHaveFocus();
});

it('lists FAQs on the whole document with why they are linked', () => {
  render(<DocumentFaqs faqs={[faq(1)]} />);
  expect(screen.getByRole('region', { name: 'RBI FAQs on this document' })).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'RBI FAQ: Question 1?' }));
  expect(screen.getByText('Matched 1')).toBeInTheDocument();
});

it('shows nothing without FAQs', () => {
  const { container } = render(<><FaqList faqs={[]} /><DocumentFaqs /></>);
  expect(container).toBeEmptyDOMElement();
});
