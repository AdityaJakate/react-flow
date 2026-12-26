import { render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { api } from '../api/client';
import type { FaqSearchResult } from '../api/types';
import { SearchPage, hitPath } from './SearchPage';

const NO_FAQS: FaqSearchResult = { q: '', total: 0, limit: 20, items: [], pages: [] };
beforeEach(() => { vi.spyOn(api, 'faqs').mockResolvedValue(NO_FAQS); });
afterEach(() => { vi.restoreAllMocks(); });

it('leads a hit to its paragraph in the full text, or to the document', () => {
  expect(hitPath({ documentCode: 'md-1', para: '11A' })).toBe('/documents/md-1?tab=full#para-11A');
  expect(hitPath({ documentCode: 'md-1' })).toBe('/documents/md-1');
});

it('makes each hit\'s title the link, and names the tab after the search', async () => {
  vi.spyOn(api, 'search').mockResolvedValue([{ documentCode: 'md-1', documentTitle: 'KYC Directions', para: '12', heading: 'Records', snippet: 'keep <b>records</b>', rank: 1 }]);
  render(<QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={['/search?q=records']}><SearchPage /></MemoryRouter></QueryClientProvider>);
  expect(await screen.findByRole('link', { name: 'Paragraph 12: Records' })).toHaveAttribute('href', '/documents/md-1?tab=full#para-12');
  expect(screen.queryByRole('link', { name: /View/ })).not.toBeInTheDocument();
  expect(document.title).toBe('Search: records · RBI Simplify');
});

const faqPage = { externalId: '179', title: 'Asset Reconstruction Companies', url: 'https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179', readOn: '2026-12-26' };

it("groups RBI's FAQs that match, each leading to its paragraph or RBI's page", async () => {
  vi.spyOn(api, 'search').mockResolvedValue([]);
  vi.mocked(api.faqs).mockResolvedValue({ ...NO_FAQS, q: 'kyc', total: 3, items: [
    { id: 1, question: 'Do ARCs need KYC?', answer: 'Yes.', faq: faqPage, snippet: 'ARCs follow <b>KYC</b>',
      links: [{ documentCode: 'md-12927', documentTitle: 'ARC KYC Directions', para: '4', kind: 'rbi_cites', label: 'RBI text' }] },
    { id: 2, question: 'What is an ARC?', answer: 'A company.', faq: faqPage, links: [] },
    { id: 3, question: 'Who checks KYC?', answer: 'The bank.', faq: faqPage,
      links: [{ documentCode: 'md-kyc', documentTitle: 'KYC Directions', kind: 'our_mapping', label: 'Our mapping' }] },
  ] });
  render(<QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={['/search?q=kyc']}><SearchPage /></MemoryRouter></QueryClientProvider>);
  const group = await screen.findByRole('region', { name: 'RBI FAQs (3)' });
  expect(within(group).getByRole('link', { name: 'Do ARCs need KYC?' })).toHaveAttribute('href', '/documents/md-12927?tab=full#para-4');
  expect(within(group).getByRole('link', { name: /What is an ARC\?/ })).toHaveAttribute('href', faqPage.url);
  expect(within(group).getAllByText('Asset Reconstruction Companies')).toHaveLength(3);
  expect(within(group).getByText('KYC', { selector: 'mark' })).toBeInTheDocument();
  // RBI's own words are RBI text on every row; only the topic match adds our mapping.
  expect(within(group).getAllByText('RBI text')).toHaveLength(3);
  const topic = within(group).getByRole('link', { name: 'Who checks KYC?' }).closest('li')!;
  expect(topic).toHaveAttribute('class', 'row');
  expect(within(topic).getByText('Our mapping')).toBeInTheDocument();
  expect(within(topic).getByText('linked by topic')).toHaveClass('sr-only');
  expect(within(group).getByRole('link', { name: 'Who checks KYC?' })).toHaveAttribute('href', '/documents/md-kyc');
  expect(api.faqs).toHaveBeenCalledWith('kyc');
});

it('leaves the FAQ group out when nothing matches', async () => {
  vi.spyOn(api, 'search').mockResolvedValue([]);
  render(<QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={['/search?q=zzz']}><SearchPage /></MemoryRouter></QueryClientProvider>);
  expect(await screen.findByText('Nothing matched')).toBeInTheDocument();
  expect(screen.queryByRole('region', { name: /RBI FAQs/ })).not.toBeInTheDocument();
});
