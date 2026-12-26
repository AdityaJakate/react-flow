import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { adminApi, type AiStatus } from '../../api/admin';
import { CONFIRM_ARM_MS } from '../../components/ui';
import { AiCard } from './AdminInboxPage';

const STATUS: AiStatus = {
  running: false, enabled: true, keySet: true, provider: 'gemini', model: 'gemini-3.8-flash', documents: {}, lastRun: {},
};

function show(status: Partial<AiStatus>) {
  vi.spyOn(adminApi, 'aiStatus').mockResolvedValue({ ...STATUS, ...status });
  render(<QueryClientProvider client={new QueryClient()}><AiCard /></QueryClientProvider>);
}
const simplify = () => screen.getByRole('button', { name: 'Simplify now' });

afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

describe('AiCard', () => {
  it('names the AI and model in use', async () => {
    show({});
    expect(await screen.findByText(/Each night Gemini \(gemini-3\.8-flash\) reads documents/)).toBeInTheDocument();
    expect(simplify()).not.toHaveAttribute('aria-disabled', 'true');
  });

  it('says why it is off', async () => {
    show({ keySet: false, provider: '', model: '', problem: 'No API key is set.' });
    expect(await screen.findByText(/^Off\. No API key is set\. Set a key for Claude/)).toBeInTheDocument();
    expect(simplify()).toHaveAttribute('aria-disabled', 'true');
    fireEvent.click(simplify());
    expect(screen.queryByRole('button', { name: 'Run and spend credits' })).not.toBeInTheDocument();
  });

  it('asks before it spends credits, and ignores a second press that comes too fast', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    show({});
    const startAi = vi.spyOn(adminApi, 'startAi').mockResolvedValue({ ...STATUS, running: true, started: true });
    await screen.findByText(/Each night Gemini/);
    fireEvent.click(simplify());
    const confirm = screen.getByRole('button', { name: 'Run and spend credits' });
    expect(confirm).toHaveAccessibleDescription('Each document it simplifies costs API credits.');
    fireEvent.click(confirm);
    expect(startAi).not.toHaveBeenCalled();

    act(() => { vi.advanceTimersByTime(CONFIRM_ARM_MS); });
    fireEvent.click(confirm);
    await waitFor(() => expect(startAi).toHaveBeenCalledTimes(1));
  });
});
