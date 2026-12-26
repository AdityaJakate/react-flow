import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App } from './App';
import { ProfileProvider } from './features/profile/profile';
import '@fontsource-variable/inter';
import '@fontsource-variable/space-grotesk';
import './styles/theme.css';
import './styles/app.css';

const client = new QueryClient({ defaultOptions: { queries: { staleTime: 60_000, refetchOnWindowFocus: false, retry: 1 } } });

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <QueryClientProvider client={client}>
      <BrowserRouter>
        <ProfileProvider><App /></ProfileProvider>
      </BrowserRouter>
    </QueryClientProvider>
  </React.StrictMode>,
);
