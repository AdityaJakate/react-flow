import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import { AppShell } from './AppShell';

function open(rbiTextReadOn?: string) {
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [], rbiTextReadOn });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><Routes><Route element={<AppShell />}><Route index element={<p>Page</p>} /></Route></Routes></MemoryRouter>
    </QueryClientProvider>,
  );
}

it('ends every page with the independence line and the latest RBI read date', async () => {
  open('2026-12-22');
  const foot = screen.getByRole('contentinfo');
  expect(await screen.findByText(/RBI text read on 22 Dec 2026/)).toBeInTheDocument();
  expect(foot).toHaveTextContent("Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026. Always check RBI's own page");
});

it('leaves the date out when nothing has been read', async () => {
  open();
  await vi.waitFor(() => expect(api.meta).toHaveBeenCalled());
  expect(screen.getByRole('contentinfo')).toHaveTextContent("Independent site, not affiliated with RBI. Always check RBI's own page");
  expect(screen.queryByText(/RBI text read on/)).not.toBeInTheDocument();
});

it('shows no RBI emblem or seal, only the eQomply logo', () => {
  open();
  const images = Array.from(document.querySelectorAll('img')).map((i) => i.getAttribute('src'));
  expect(images).toEqual(['/eqomply-logo.jpeg']);
});
