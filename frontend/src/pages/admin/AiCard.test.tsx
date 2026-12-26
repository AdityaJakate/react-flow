import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { adminApi, type AiStatus } from '../../api/admin';
import { AiCard } from './AdminInboxPage';

function show(status: Partial<AiStatus>) {
  vi.spyOn(adminApi, 'aiStatus').mockResolvedValue({
    running: false, enabled: true, keySet: true, provider: 'gemini', model: 'gemini-3.8-flash', documents: {}, lastRun: {}, ...status,
  });
  render(<QueryClientProvider client={new QueryClient()}><AiCard /></QueryClientProvider>);
}

afterEach(() => vi.restoreAllMocks());

describe('AiCard', () => {
  it('names the AI and model in use', async () => {
    show({});
    expect(await screen.findByText(/Each night Gemini \(gemini-3\.8-flash\) reads documents/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Simplify now' })).toBeEnabled();
  });

  it('says why it is off', async () => {
    show({ keySet: false, provider: '', model: '', problem: 'No API key is set.' });
    expect(await screen.findByText(/^Off\. No API key is set\. Set a key for Claude/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Simplify now' })).toBeDisabled();
  });
});
