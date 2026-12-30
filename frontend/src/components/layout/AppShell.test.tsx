import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { ProfileProvider } from '../../features/profile/profile';
import { api } from '../../api/client';
import { AppShell } from './AppShell';

afterEach(() => localStorage.clear());

function open(rbiTextReadOn?: string, path = '/') {
  vi.spyOn(api, 'meta').mockResolvedValue({ regulators: [], entityTypes: [], rbiTextReadOn });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes><Route element={<AppShell />}><Route path="*" element={<p>Page</p>} /></Route></Routes>
        </MemoryRouter>
      </ProfileProvider>
    </QueryClientProvider>,
  );
}

it('ends every page with the independence line and the latest RBI read date', async () => {
  open('2026-12-22');
  const foot = screen.getByRole('contentinfo');
  expect(await screen.findByText(/RBI text read on 22 Dec 2026/)).toBeInTheDocument();
  expect(foot).toHaveTextContent("Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026. Always check RBI's own page");
});

it('says in the footer that RBI Simplify is independent of the Reserve Bank of India', async () => {
  open('2026-12-22');
  await screen.findByText(/RBI text read on 22 Dec 2026/);
  expect(screen.getByRole('contentinfo')).toHaveTextContent('RBI Simplify is independent of the Reserve Bank of India.');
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

it('starts with a skip link that moves the keyboard to the page', () => {
  open();
  const skip = screen.getByRole('link', { name: 'Skip to content' });
  const focusable = document.querySelectorAll('a[href], button, input');
  expect(focusable[0]).toBe(skip);
  fireEvent.click(skip);
  expect(screen.getByRole('main')).toHaveFocus();
  expect(screen.getByRole('main')).toHaveAttribute('id', 'main');
});

it('shows the scope switch on the overview and keeps All in the menu links', () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC' }));
  open(undefined, '/overview?scope=all');
  expect(screen.getByRole('radio', { name: 'All' })).toHaveAttribute('aria-checked', 'true');
  expect(screen.getByRole('link', { name: 'Obligations' })).toHaveAttribute('href', '/obligations?scope=all');
  expect(screen.getByRole('link', { name: 'Penalties' })).toHaveAttribute('href', '/penalties');
});

it('has no scope switch on other pages', () => {
  localStorage.setItem('rbi.profile', JSON.stringify({ entityType: 'NBFC' }));
  open(undefined, '/penalties');
  expect(screen.queryByRole('radiogroup', { name: 'Which to show' })).not.toBeInTheDocument();
});

it('keeps Obligations lit on Returns and Documents lit on the crosswalk', async () => {
  open(undefined, '/returns');
  expect(screen.getByRole('link', { name: 'Obligations' })).toHaveClass('is-active');
  expect(screen.getByRole('link', { name: 'Documents' })).not.toHaveClass('is-active');
});

it('holds the one polite live region for the whole site', () => {
  open();
  expect(screen.getByTestId('live-region')).toHaveAttribute('aria-live', 'polite');
});

it('lights Overview on the Following page, which has no rail item of its own', async () => {
  open(undefined, '/following');
  expect(screen.getByRole('link', { name: 'Overview' })).toHaveClass('is-active');
});

it('links the public accuracy page from the footer', async () => {
  open('2026-12-22');
  await screen.findByText(/RBI text read on 22 Dec 2026/);
  expect(screen.getByRole('link', { name: 'How accurate is RBI Simplify?' })).toHaveAttribute('href', '/accuracy');
});
