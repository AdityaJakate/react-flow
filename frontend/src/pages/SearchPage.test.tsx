import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { api } from '../api/client';
import { SearchPage, hitPath } from './SearchPage';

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
