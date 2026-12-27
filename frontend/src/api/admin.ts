import { request } from './client';

export type DocumentForm = {
  code: string; type: string; title: string; shortTitle?: string; refNo?: string; issuedOn: string;
  effectiveText?: string; status?: string; addressee?: string; line?: string; sourceUrl?: string;
  summary: string[]; todos: string[]; applicability?: unknown; reason?: string; notReason?: string;
  deadlineOn?: string; deadlineWhat?: string; published: boolean;
};
export type DocRow = { code: string; type: string; title: string; issuedOn: string; status?: string; published: boolean; updatedAt?: string };
export type InboxRow = { id: number; feed: string; title: string; link?: string; publishedAt?: string; status: string; documentCode?: string };

export const adminApi = {
  me: () => request<{ signedIn: boolean; username?: string }>('/api/auth/me'),
  login: (username: string, password: string) =>
    request<{ signedIn: boolean; username?: string }>('/api/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) }),
  logout: () => request('/api/auth/logout', { method: 'POST' }),
  documents: () => request<DocRow[]>('/api/admin/documents'),
  document: (code: string) => request<DocumentForm>(`/api/admin/documents/${encodeURIComponent(code)}`),
  create: (f: DocumentForm) => request<DocumentForm>('/api/admin/documents', { method: 'POST', body: JSON.stringify(f) }),
  update: (code: string, f: DocumentForm) =>
    request<DocumentForm>(`/api/admin/documents/${encodeURIComponent(code)}`, { method: 'PUT', body: JSON.stringify(f) }),
  remove: (code: string) => request(`/api/admin/documents/${encodeURIComponent(code)}`, { method: 'DELETE' }),
  inbox: (status = 'NEW') => request<InboxRow[]>(`/api/admin/inbox?status=${status}`),
  refreshInbox: () => request<Record<string, unknown>>('/api/admin/inbox/refresh', { method: 'POST' }),
  rbiImportStatus: () => request<RbiImportStatus>('/api/admin/import/rbi'),
  startRbiImport: () => request<RbiImportStatus>('/api/admin/import/rbi', { method: 'POST' }),
  activity: (days: number) => request<ActivityReport>(`/api/admin/activity?days=${days}`),
  aiStatus: () => request<AiStatus>('/api/admin/ai/simplify'),
  startAi: () => request<AiStatus>('/api/admin/ai/simplify', { method: 'POST' }),
  setInboxStatus: (id: number, status: string, documentCode?: string) =>
    request<InboxRow>(`/api/admin/inbox/${id}/status`, { method: 'POST', body: JSON.stringify({ status, documentCode }) }),
  jobs: () => request<JobList>('/api/admin/jobs'),
  /** Starts a run in the background and returns the job as it is now. A 409 means it is already running or can't run here. */
  runJob: (id: string) => request<Job>(`/api/admin/jobs/${encodeURIComponent(id)}/run`, { method: 'POST' }),
};

export interface RbiImportStatus {
  running: boolean; enabled: boolean; started?: boolean;
  documents: Record<string, number>;
  nextNotificationId: number;
  lastRun: Record<string, unknown>;
}

/** Totals only: the API doesn't store who clicked. */
export type DocumentClicks = { documentCode: string; title: string; type?: string; people: number; opens: number; rbiClicks: number };
export type TabClicks = { tab: string; clicks: number };
export type ActivityReport = { documents: DocumentClicks[]; tabs: TabClicks[] };

export interface AiStatus {
  running: boolean; enabled: boolean; keySet: boolean; provider: string; model: string; started?: boolean;
  /** Why the AI step is off, in one sentence. */
  problem?: string;
  documents: Record<string, number>;
  lastRun: { outcomes?: Record<string, number>; inputTokens?: number; outputTokens?: number; finishedAt?: string; error?: string };
}

export type RunTrigger = 'SCHEDULE' | 'MANUAL' | 'STARTUP';
export type RunOutcome = 'SUCCEEDED' | 'FAILED' | 'SKIPPED';

/** One run of a job. The server keeps these in memory only, so the list starts again when it restarts. */
export interface JobRun {
  trigger: RunTrigger; triggeredBy?: string;
  startedAt: string; finishedAt?: string;
  outcome?: RunOutcome; summary?: string; error?: string;
}

export interface Job {
  id: string; name: string; description: string;
  cron: string; scheduleText: string;
  /** Only when this job's schedule is on. */
  nextRunAt?: string;
  scheduled: boolean;
  available: boolean; unavailableReason?: string;
  costsCredits: boolean;
  running: boolean; currentRun?: JobRun;
  /** Newest first, at most 10. */
  runs: JobRun[];
}

export interface JobList { scheduledRunsOn: boolean; jobs: Job[] }
