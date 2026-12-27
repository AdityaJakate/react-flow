import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { adminApi, type Job, type JobList, type JobRun } from '../../api/admin';
import { ApiError } from '../../api/client';
import { CONFIRM_ARM_MS } from '../../components/ui';
import { AdminJobsPage } from './AdminJobsPage';
import { POLL_MS } from './jobs/useJobs';

const at = (h: number, m: number) => new Date(2026, 11, 26, h, m).toISOString();

const FEEDS: Job = {
  id: 'rss-ingest', name: 'RBI feeds', description: 'Reads RBI feeds into the inbox.', cron: '0 0 */6 * * *',
  scheduleText: 'Every 6 hours', nextRunAt: at(13, 30), scheduled: true, available: true, costsCredits: false, running: false,
  runs: [{ trigger: 'SCHEDULE', startedAt: at(7, 30), finishedAt: new Date(2026, 11, 26, 7, 30, 12).toISOString(), outcome: 'SUCCEEDED', summary: '3 new items' }],
};
const AI: Job = {
  id: 'ai-simplify', name: 'AI summaries', description: 'Simplifies documents.', cron: '0 0 2 * * *',
  scheduleText: 'Every day at 02:00 IST', scheduled: false, available: true, costsCredits: true, running: false, runs: [],
};
const RUNNING: Job = { ...FEEDS, running: true, currentRun: { trigger: 'MANUAL', triggeredBy: 'admin', startedAt: at(9, 0) } };
const finished = (run: Partial<JobRun>): Job => ({
  ...FEEDS, runs: [{ trigger: 'MANUAL', triggeredBy: 'admin', startedAt: at(9, 0), finishedAt: at(9, 1), outcome: 'SUCCEEDED', ...run }, ...FEEDS.runs],
});
const list = (jobs: Job[], scheduledRunsOn = true): JobList => ({ scheduledRunsOn, jobs });

const renderPage = (path = '/admin/jobs') => render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[path]}><AdminJobsPage /></MemoryRouter>
  </QueryClientProvider>,
);

/** Shows the page; the list reads give these replies in turn, then the last one again. */
function show(...replies: JobList[]) {
  return showAt('/admin/jobs', ...replies);
}
function showAt(path: string, ...replies: JobList[]) {
  const jobs = vi.spyOn(adminApi, 'jobs');
  replies.forEach((r, i) => (i === replies.length - 1 ? jobs.mockResolvedValue(r) : jobs.mockResolvedValueOnce(r)));
  renderPage(path);
  return jobs;
}
const card = (name: string) => screen.getByRole('heading', { name }).closest('section')!;
const runButton = (name: string) => screen.getByRole('button', { name: `Run ${name} now` });
const liveRegion = () => document.querySelector('[aria-live="polite"]')!;
/** Moves faked timers on and lets the queries they start settle. */
const tick = (ms: number) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });
const pollWithFakeTimers = () => vi.useFakeTimers({ shouldAdvanceTime: true });

afterEach(() => { vi.restoreAllMocks(); vi.useRealTimers(); });

describe('AdminJobsPage', () => {
  it('moves to the job a link names, as How it works links to it', async () => {
    showAt('/admin/jobs#job-ai-simplify', list([FEEDS, AI]));
    await waitFor(() => expect(card('AI summaries')).toHaveFocus());
    expect(card('AI summaries')).toHaveAttribute('id', 'job-ai-simplify');
  });

  it('shows each job with its schedule, last run, next run and recent runs', async () => {
    show(list([FEEDS]));
    const feeds = within(await screen.findByRole('heading', { name: 'RBI feeds' }).then((h) => h.closest('section')!));
    expect(feeds.getByText('Every 6 hours')).toBeInTheDocument();
    expect(feeds.getByText('26 Dec 2026, 07:30').parentElement).toHaveTextContent('26 Dec 2026, 07:30 · took 12 sec');
    expect(feeds.getByText('26 Dec 2026, 13:30').parentElement).toHaveTextContent(/^26 Dec 2026, 13:30 \(.+\)$/);
    expect(feeds.getByText('Succeeded').parentElement).toHaveTextContent('Succeeded 3 new items');
    expect(feeds.getByText('On schedule')).toBeInTheDocument();
    expect(screen.queryByText('Schedules are off')).not.toBeInTheDocument();
  });

  it('says when schedules are off, and what a job with no schedule and no runs shows', async () => {
    show(list([AI], false));
    expect(await screen.findByText('Schedules are off')).toBeInTheDocument();
    const ai = within(card('AI summaries'));
    expect(ai.getByText('Schedule off')).toBeInTheDocument();
    expect(ai.getByText('Costs API credits')).toBeInTheDocument();
    expect(ai.getByText('Only when you press Run now')).toBeInTheDocument();
    expect(ai.getByText('Not run since the server started')).toBeInTheDocument();
    expect(ai.getByText('No runs since the server started.')).toBeInTheDocument();
  });

  it('runs a job, then blocks the button while it runs', async () => {
    show(list([FEEDS]), list([RUNNING]));
    const runJob = vi.spyOn(adminApi, 'runJob').mockResolvedValue(RUNNING);
    await screen.findByText('RBI feeds');
    fireEvent.click(runButton('RBI feeds'));
    await waitFor(() => expect(runJob).toHaveBeenCalledWith('rss-ingest'));
    expect(await screen.findByText('Running since')).toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'RBI feeds is running' });
    expect(button).toHaveTextContent('Running');
    expect(button).toHaveAttribute('aria-disabled', 'true');
    expect(within(card('RBI feeds')).getByText('By admin')).toBeInTheDocument();
    expect(liveRegion()).toHaveTextContent('RBI feeds started');
    fireEvent.click(button);
    expect(runJob).toHaveBeenCalledTimes(1);
  });

  it('asks a second time before a job that spends AI credits, and ignores a second press that comes too fast', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    show(list([AI]));
    const runJob = vi.spyOn(adminApi, 'runJob').mockResolvedValue({ ...AI, running: true });
    await screen.findByText('AI summaries');
    fireEvent.click(runButton('AI summaries'));
    expect(runJob).not.toHaveBeenCalled();
    const confirm = screen.getByRole('button', { name: 'Run and spend credits' });
    expect(confirm).toHaveFocus();
    expect(confirm).toHaveAccessibleDescription('Each document it simplifies costs API credits.');
    fireEvent.click(confirm);
    expect(runJob).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(runButton('AI summaries')).toHaveFocus();
    fireEvent.click(runButton('AI summaries'));
    fireEvent.keyDown(screen.getByRole('button', { name: 'Run and spend credits' }), { key: 'Escape' });
    expect(runJob).not.toHaveBeenCalled();

    fireEvent.click(runButton('AI summaries'));
    act(() => { vi.advanceTimersByTime(CONFIRM_ARM_MS); });
    await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Run and spend credits' })); });
    expect(runJob).toHaveBeenCalledTimes(1);
    expect(runJob).toHaveBeenCalledWith('ai-simplify');
  });

  it('blocks a job that cannot run here and says why', async () => {
    show(list([{ ...AI, available: false, unavailableReason: 'No API key is set.' }]));
    const runJob = vi.spyOn(adminApi, 'runJob');
    await screen.findByText('AI summaries');
    expect(screen.getByText("Can't run here")).toBeInTheDocument();
    expect(screen.getByText("Can't run on this server. No API key is set.")).toBeInTheDocument();
    expect(runButton('AI summaries')).toHaveAttribute('aria-disabled', 'true');
    fireEvent.click(runButton('AI summaries'));
    expect(screen.queryByRole('button', { name: 'Run and spend credits' })).not.toBeInTheDocument();
    expect(runJob).not.toHaveBeenCalled();
  });

  it('says so when the job is already running, and drops that line once the run finishes', async () => {
    pollWithFakeTimers();
    const jobs = show(list([FEEDS]), list([RUNNING]), list([finished({})]));
    vi.spyOn(adminApi, 'runJob').mockRejectedValue(new ApiError(409, "It's already running."));
    await screen.findByText('RBI feeds');
    fireEvent.click(runButton('RBI feeds'));
    expect(await screen.findByRole('alert')).toHaveTextContent("It's already running. This page now shows that run.");
    await waitFor(() => expect(jobs).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('Running since')).toBeInTheDocument();

    await tick(POLL_MS);
    expect(jobs).toHaveBeenCalledTimes(3);
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
  });

  it("shows the server's reason when a job can't start here", async () => {
    show(list([FEEDS]));
    vi.spyOn(adminApi, 'runJob').mockRejectedValue(new ApiError(409, 'Reading RBI feeds is off on this server.'));
    await screen.findByText('RBI feeds');
    fireEvent.click(runButton('RBI feeds'));
    expect(await screen.findByRole('alert')).toHaveTextContent(/^Reading RBI feeds is off on this server\.$/);
  });

  it('marks a job whose last run failed and shows the error on that run', async () => {
    show(list([{ ...FEEDS, runs: [{ trigger: 'STARTUP', startedAt: at(8, 0), finishedAt: at(8, 1), outcome: 'FAILED', error: 'RBI did not answer' }, ...FEEDS.runs] }]));
    expect(await screen.findByText('Last run failed')).toBeInTheDocument();
    expect(screen.getByText('Failed: RBI did not answer', { exact: false })).toBeInTheDocument();
    expect(screen.getByText('When the server started')).toBeInTheDocument();
  });

  it('says when the server has no jobs', async () => {
    show(list([]));
    expect(await screen.findByText('No scheduled jobs on this server.')).toBeInTheDocument();
  });

  it('shows the error when the first read fails', async () => {
    const jobs = vi.spyOn(adminApi, 'jobs').mockRejectedValue(new ApiError(500, 'The database is down.'));
    renderPage();
    expect(await screen.findByRole('alert')).toHaveTextContent('The database is down.');
    expect(jobs).toHaveBeenCalledTimes(1);
  });
});

describe('AdminJobsPage polling', () => {
  it('reads the list every 5 s while a job runs and stops once it finishes', async () => {
    pollWithFakeTimers();
    const jobs = show(list([RUNNING]), list([RUNNING]), list([finished({ summary: '2 new items' })]));
    await screen.findByText('Running since');
    expect(jobs).toHaveBeenCalledTimes(1);
    await tick(POLL_MS);
    expect(jobs).toHaveBeenCalledTimes(2);
    await tick(POLL_MS);
    expect(jobs).toHaveBeenCalledTimes(3);
    await waitFor(() => expect(screen.queryByText('Running since')).not.toBeInTheDocument());
    await tick(POLL_MS * 3);
    expect(jobs).toHaveBeenCalledTimes(3);
  });

  it('never reads the list again while nothing runs', async () => {
    pollWithFakeTimers();
    const jobs = show(list([FEEDS, AI]));
    await screen.findByText('RBI feeds');
    await tick(POLL_MS * 4);
    expect(jobs).toHaveBeenCalledTimes(1);
  });

  it('says nothing on the first read, then says when a run finishes', async () => {
    pollWithFakeTimers();
    show(list([RUNNING]), list([finished({ summary: '2 new items' })]));
    await screen.findByText('Running since');
    expect(liveRegion()).toBeEmptyDOMElement();
    await tick(POLL_MS);
    await waitFor(() => expect(liveRegion()).toHaveTextContent('RBI feeds finished: Succeeded'));
  });

  it('says when a run fails, with a stand-in when the server gave no reason', async () => {
    pollWithFakeTimers();
    show(list([RUNNING]), list([finished({ outcome: 'FAILED', error: '' })]));
    await screen.findByText('Running since');
    await tick(POLL_MS);
    await waitFor(() => expect(liveRegion()).toHaveTextContent('RBI feeds failed: no reason given'));
    expect(within(card('RBI feeds')).getByText('Failed: no reason given', { exact: false })).toBeInTheDocument();
  });

  it("keeps the cards when a later read fails, and says the page couldn't refresh", async () => {
    pollWithFakeTimers();
    const jobs = show(list([RUNNING]));
    await screen.findByText('Running since');
    jobs.mockRejectedValue(new ApiError(500, 'The database is down.'));
    await tick(POLL_MS);
    expect(await screen.findByText("Couldn't refresh this page. It shows what it last read.")).toBeInTheDocument();
    expect(card('RBI feeds')).toBeInTheDocument();
    expect(screen.getByText('Running since')).toBeInTheDocument();

    jobs.mockResolvedValue(list([finished({})]));
    await tick(POLL_MS);
    await waitFor(() => expect(screen.queryByText("Couldn't refresh this page. It shows what it last read.")).not.toBeInTheDocument());
    expect(jobs).toHaveBeenCalledTimes(3);
  });
});
