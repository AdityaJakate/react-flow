import type { ReactElement } from 'react';
import { render } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { LiveRegionProvider, Toaster } from '../components/ui';
import { ProfileProvider } from '../features/profile/profile';

/** Shows the address, so a test can check what a page wrote to it. */
export function Location() {
  const l = useLocation();
  return <p data-testid="location">{l.pathname}{l.search}{l.hash}</p>;
}

/**
 * Renders a page the way the app does: a fresh query cache (no retries), the saved profile, the router at `path`
 * and the shared live region and toasts. With `route`, the element is mounted at that route pattern so params work.
 */
export function renderPage(ui: ReactElement, { path = '/', route }: { path?: string; route?: string } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ProfileProvider>
        <MemoryRouter initialEntries={[path]}>
          <LiveRegionProvider>
            {route ? <Routes><Route path={route} element={ui} /></Routes> : ui}
            <Location />
            <Toaster />
          </LiveRegionProvider>
        </MemoryRouter>
      </ProfileProvider>
    </QueryClientProvider>,
  );
}

export const PROFILE_KEY = 'rbi.profile';
export const saveProfile = (p: Record<string, unknown>) => localStorage.setItem(PROFILE_KEY, JSON.stringify(p));
