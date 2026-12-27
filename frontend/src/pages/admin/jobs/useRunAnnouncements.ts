import { useEffect, useRef, useState } from 'react';
import type { Job } from '../../../api/admin';
import type { Announcement } from '../../../components/ui';
import { failureReason, lastFinished, OUTCOME } from './jobText';

/** What changed for one job between two reads of the list, or undefined when nothing worth saying did. */
export function runChange(before: Job, now: Job): string | undefined {
  if (!before.running && now.running) return `${now.name} started`;
  if (!before.running || now.running) return undefined;
  const run = lastFinished(now);
  if (run?.outcome === 'FAILED') return `${now.name} failed: ${failureReason(run)}`;
  return `${now.name} finished${run?.outcome ? `: ${OUTCOME[run.outcome].label}` : ''}`;
}

/** What to say in a polite live region: only starts and finishes, never each poll and never the first read. */
export function useRunAnnouncements(jobs?: Job[]): Announcement | undefined {
  const previous = useRef<Map<string, Job>>();
  const [announcement, setAnnouncement] = useState<Announcement>();
  useEffect(() => {
    if (!jobs) return;
    const before = previous.current;
    previous.current = new Map(jobs.map((j) => [j.id, j]));
    if (!before) return;
    const changes = jobs.flatMap((j) => {
      const was = before.get(j.id);
      const change = was && runChange(was, j);
      return change ? [change] : [];
    });
    if (changes.length) setAnnouncement((a) => ({ id: (a?.id ?? 0) + 1, text: changes.join('. ') }));
  }, [jobs]);
  return announcement;
}
