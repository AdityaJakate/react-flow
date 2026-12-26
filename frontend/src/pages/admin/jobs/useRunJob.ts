import { useEffect, useRef } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { adminApi, type Job } from '../../../api/admin';
import { ApiError } from '../../../api/client';
import { jobsQuery } from './useJobs';

const ALREADY_RUNNING = "It's already running.";

/** The line to show when a run could not start. A busy job says the page now shows that run. */
export function runErrorText(error: unknown): string | undefined {
  if (!error) return undefined;
  if (error instanceof ApiError && error.status === 409 && error.message.startsWith(ALREADY_RUNNING)) {
    return `${ALREADY_RUNNING} This page now shows that run.`;
  }
  return error instanceof Error ? error.message : 'Something went wrong.';
}

/**
 * Starts a job, puts the returned job into the list straight away, then refetches the list either way.
 * Forgets a failed start once the job's run finishes, so an old "already running" line doesn't linger.
 */
export function useRunJob(job: Job) {
  const qc = useQueryClient();
  const run = useMutation({
    mutationFn: () => adminApi.runJob(job.id),
    onSuccess: (started: Job) => qc.setQueryData(jobsQuery.queryKey, (list) =>
      list && { ...list, jobs: list.jobs.map((j) => (j.id === started.id ? started : j)) }),
    onSettled: () => qc.invalidateQueries({ queryKey: jobsQuery.queryKey }),
  });
  const { reset } = run;
  const wasRunning = useRef(job.running);
  useEffect(() => {
    if (wasRunning.current && !job.running) reset();
    wasRunning.current = job.running;
  }, [job.running, reset]);
  return run;
}
