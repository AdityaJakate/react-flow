import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { adminApi, type FlowStep, type HowItWorks } from '../../api/admin';
import { renderPage } from '../../test/render';
import { AdminHowItWorksPage } from './AdminHowItWorksPage';

const step = (s: Partial<FlowStep>): FlowStep => ({
  id: 'x', name: 'Step', kind: 'person', what: '', when: '', scheduled: false, available: true, inputs: [], outputs: [], ...s,
});

const DATA: HowItWorks = {
  steps: [
    step({ id: 'rss-ingest', kind: 'job', jobId: 'rss-ingest', name: "Check RBI's feeds", what: "Looks at RBI's news feeds for new circulars and notifications.",
      when: 'Every 6 hours', scheduled: true, nextRunAt: new Date(Date.now() + 2 * 3600_000).toISOString(),
      lastRun: { trigger: 'SCHEDULE', startedAt: '2026-12-27T06:30:00Z', finishedAt: '2026-12-27T06:31:00Z', outcome: 'SUCCEEDED' },
      inputs: ["RBI's RSS feeds", 'The last item read'], outputs: ['New items in the RBI inbox'] }),
    step({ id: 'ai-simplify', kind: 'job', jobId: 'ai-simplify', name: 'Simplify with AI', when: 'Every day at 02:00', available: false, unavailableReason: 'No AI key is set.' }),
    step({ id: 'editor-review', kind: 'person', name: 'Editor review', when: 'When an editor has time', inputs: ['Duties to check'], outputs: ['Reviewed duties'] }),
    // Its id once read as an editor's step; the kind says readers.
    step({ id: 'publishing', kind: 'readers', name: 'Readers report errors', when: 'Any time' }),
  ],
  parsers: [
    { id: 'rbi-page', name: 'RBI page reader', usedBy: "Read RBI's pages", rules: ['Reads numbered paragraphs.', 'Keeps tables as text.'], limits: ['Skips scanned PDFs.'] },
    { id: 'due', name: 'Due date reader', usedBy: 'Simplify with AI', rules: ['Reads "within N days".'], limits: [] },
  ],
  limits: ['Old circulars before 2015 are not read.'],
};

afterEach(() => vi.restoreAllMocks());

it('shows the flow as numbered steps with when they run, what goes in and out, and how the last run went', async () => {
  vi.spyOn(adminApi, 'howItWorks').mockResolvedValue(DATA);
  renderPage(<AdminHowItWorksPage />, { path: '/admin/how-it-works' });
  const flow = await screen.findByRole('list', { name: 'Steps from RBI to readers' });
  const items = within(flow).getAllByRole('listitem').filter((li) => li.parentElement === flow);
  expect(items).toHaveLength(4); // the list numbers them
  const feeds = within(flow).getByRole('region', { name: "Check RBI's feeds" });
  expect(within(feeds).getByText('Runs by itself')).toBeInTheDocument();
  expect(within(feeds).getByText('Last run worked')).toBeInTheDocument();
  expect(within(feeds).getByText('When').nextElementSibling).toHaveTextContent('Every 6 hours');
  expect(within(feeds).getByText('Next run').nextElementSibling).toHaveTextContent('(in 2 hours)');
  expect(within(feeds).getByText('Last run').nextElementSibling).toHaveTextContent('Worked');
  const goesIn = within(feeds).getByText('Goes in').nextElementSibling as HTMLElement;
  expect(within(goesIn).getAllByRole('listitem').map((li) => li.textContent)).toEqual(["RBI's RSS feeds", 'The last item read']);
  expect(within(feeds).getByRole('link', { name: 'Open in Scheduled jobs' })).toHaveAttribute('href', '/admin/jobs#job-rss-ingest');

  const ai = within(flow).getByRole('region', { name: 'Simplify with AI' });
  expect(ai.closest('li')).toHaveClass('is-ai');
  expect(within(ai).getByText('Runs when you press Run now')).toBeInTheDocument();
  expect(within(ai).getAllByText('Not run since the server started')).toHaveLength(1); // the badge; no Last run line
  expect(within(ai).queryByText('Last run')).not.toBeInTheDocument();
  expect(within(ai).getByText("Can't run here", { selector: '.badge' })).toBeInTheDocument();
  expect(within(ai).getByText("Can't run here. No AI key is set.")).toBeInTheDocument();
  expect(within(ai).getByText('Next run').nextElementSibling).toHaveTextContent('Only when someone presses Run now');

  const review = within(flow).getByRole('region', { name: 'Editor review' });
  expect(review.closest('li')).toHaveClass('is-person');
  expect(within(review).getByText('A person does this')).toBeInTheDocument();
  expect(within(review).queryByText('Next run')).not.toBeInTheDocument();
  expect(within(review).queryByRole('link')).not.toBeInTheDocument();

  const readers = within(flow).getByRole('region', { name: 'Readers report errors' });
  expect(within(readers).getByText('Readers do this')).toBeInTheDocument();
  expect(within(readers).queryByText('A person does this')).not.toBeInTheDocument();
});

it('lists the parsing rules closed, opens them all at once, and lists the known limits', async () => {
  vi.spyOn(adminApi, 'howItWorks').mockResolvedValue(DATA);
  renderPage(<AdminHowItWorksPage />, { path: '/admin/how-it-works' });
  const reader = await screen.findByRole('button', { name: 'RBI page reader 2' });
  expect(reader).toHaveAttribute('aria-expanded', 'false');
  fireEvent.click(screen.getByRole('button', { name: 'Open all' }));
  expect(reader).toHaveAttribute('aria-expanded', 'true');
  expect(screen.getByText('Used by Read RBI\'s pages.')).toBeInTheDocument();
  expect(screen.getByText('Skips scanned PDFs.')).toBeInTheDocument();
  expect(screen.getByText('No limits listed.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Close all' }));
  expect(reader).toHaveAttribute('aria-expanded', 'false');
  expect(screen.getByText('Old circulars before 2015 are not read.')).toBeInTheDocument();
});

it('jumps to a section and moves the keyboard there', async () => {
  vi.spyOn(adminApi, 'howItWorks').mockResolvedValue(DATA);
  renderPage(<AdminHowItWorksPage />, { path: '/admin/how-it-works' });
  const nav = await screen.findByRole('navigation', { name: 'On this page' });
  fireEvent.click(within(nav).getByRole('link', { name: 'Known limits' }));
  expect(screen.getByRole('heading', { name: 'Known limits' })).toHaveFocus();
});

it('says when there is nothing to show, and shows the error on a failed first read', async () => {
  const read = vi.spyOn(adminApi, 'howItWorks').mockResolvedValue({ steps: [], parsers: [], limits: [] });
  const { unmount } = renderPage(<AdminHowItWorksPage />, { path: '/admin/how-it-works' });
  expect(await screen.findByText('Nothing to show yet.')).toBeInTheDocument();
  expect(screen.getByText('No known limits listed.')).toBeInTheDocument();
  unmount();
  read.mockRejectedValue(new Error('Could not reach the server.'));
  renderPage(<AdminHowItWorksPage />, { path: '/admin/how-it-works' });
  await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Could not reach the server.'));
});
