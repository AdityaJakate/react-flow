import { queryOptions, useQuery } from '@tanstack/react-query';
import { adminApi, type JobList } from '../../../api/admin';

/** How often the page reads the list again while any job runs. */
export const POLL_MS = 5_000;

const anyRunning = (list?: JobList) => !!list?.jobs.some((j) => j.running);

/** The jobs list query: one key, one fetch, and a refetch every 5 s only while a job runs. */
export const jobsQuery = queryOptions({
  queryKey: ['admin-jobs'],
  queryFn: () => adminApi.jobs(),
  refetchInterval: (q) => (anyRunning(q.state.data) ? POLL_MS : false),
});

export const useJobs = () => useQuery(jobsQuery);
