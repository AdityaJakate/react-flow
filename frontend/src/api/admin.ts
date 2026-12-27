import { request } from './client';
import type { ApplicabilityFrom, ClassifiedBy, DueRule, DutyFunction, DutyType, GateState, RbiReturn, StatusKind } from './types';

export type EndKind = 'Withdrawn' | 'Superseded' | 'Repealed';

export type DocumentForm = {
  code: string; type: string; title: string; shortTitle?: string; refNo?: string; issuedOn: string;
  effectiveText?: string;
  /** Free-text status note; the status itself is worked out from the dates. */
  status?: string;
  addressee?: string; line?: string; sourceUrl?: string;
  /** Left blank, the server works it out from the effective wording or the issue date. */
  effectiveOn?: string;
  /** Ignored, with endedOn and endedByCode, when there is no end. */
  endKind?: EndKind; endedOn?: string; endedByCode?: string;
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
  digest: () => request<DigestAdmin>('/api/admin/digest'),
  reviewQueue: (f: ReviewQueueFilter) => request<ReviewQueuePage>(`/api/admin/review/queue?${queueParams(f)}`),
  reviewItem: (code: string) => request<ReviewItem>(`/api/admin/review/items/${enc(code)}`),
  setReviewed: (code: string, reviewed: boolean) =>
    request<unknown>(`/api/admin/obligations/${enc(code)}/review`, { method: 'POST', body: JSON.stringify({ reviewed }) }),
  classify: (code: string, dutyType: DutyType, functions: DutyFunction[]) =>
    request<unknown>(`/api/admin/obligations/${enc(code)}/classification`, { method: 'PUT', body: JSON.stringify({ dutyType, functions }) }),
  /** `rule` null: everyone the document covers. The server checks the rule and says what is wrong with it. */
  setApplicability: (code: string, rule: unknown) =>
    request<ReviewItem>(`/api/admin/obligations/${enc(code)}/applicability`, { method: 'PUT', body: JSON.stringify({ rule }) }),
  reportsFor: (code: string) => request<ErrorReport[]>(`/api/admin/obligations/${enc(code)}/reports`),
  setReportStatus: (id: number, status: ErrorReport['status']) =>
    request<ErrorReport>(`/api/admin/reports/${id}`, { method: 'PUT', body: JSON.stringify({ status }) }),
  /** Sets when a return is due from RBI's wording; the server reads it with the duties' parser and says what it can't. */
  setReturnDue: (id: number, due: ReturnDueRequest) =>
    request<RbiReturn>(`/api/admin/returns/${id}/due`, { method: 'PUT', body: JSON.stringify(due) }),
  clearReturnDue: (id: number) => request<void>(`/api/admin/returns/${id}/due`, { method: 'DELETE' }),
  jobs: () => request<JobList>('/api/admin/jobs'),
  /** Starts a run in the background and returns the job as it is now. A 409 means it is already running or can't run here. */
  runJob: (id: string) => request<Job>(`/api/admin/jobs/${encodeURIComponent(id)}/run`, { method: 'POST' }),
};

export type ReturnDueRequest = { dueText: string; documentCode: string; para: string };

const enc = encodeURIComponent;

export type ReviewQueueFilter = { state?: 'unchecked' | 'reviewed'; entityType?: string; document?: string; page?: number; size?: number };

/** The queue's query string; empty filters are left out. */
export function queueParams(f: ReviewQueueFilter): string {
  const p = new URLSearchParams({ state: f.state ?? 'unchecked', page: String(f.page ?? 0), size: String(f.size ?? 20) });
  if (f.entityType) p.set('entityType', f.entityType);
  if (f.document) p.set('document', f.document);
  return p.toString();
}

/** A duty as the review screen sees it: the AI's work, RBI's stored paragraphs beside it, and its reports. */
export type ReviewItem = {
  code: string; documentCode: string; documentTitle: string; para?: string; title: string;
  /** "ai" or "editor". */
  source?: string;
  reviewState: 'unchecked' | 'reviewed'; reviewedBy?: string; reviewedAt?: string;
  quoteVerified: boolean; dueKind?: string;
  dutyType?: DutyType; functions: DutyFunction[]; classifiedBy?: ClassifiedBy; penalisedTheme: boolean;
  plain?: string; steps: string[];
  /** The AI's quote, shown to editors even when it isn't matched to RBI's text; `quoteVerified` says which. */
  storedQuote?: string;
  due?: DueRule; dueText: string;
  applicability?: unknown; applicabilityFrom: ApplicabilityFrom; documentApplicability?: unknown;
  documentSourceUrl?: string; documentStatusKind: StatusKind;
  /** RBI's stored text of the cited paragraphs; empty when not stored. */
  paragraphs: { no: string; chapter?: string; text: string }[];
  textStored: boolean;
  reportsNew: number; reportsTotal: number;
};
export type ReviewQueuePage = { items: ReviewItem[]; page: number; size: number; total: number };

export type ErrorReport = {
  id: number; obligationCode: string; obligationTitle?: string; message: string; contact?: string;
  createdAt: string; status: 'new' | 'done';
};

export type DigestAdmin = {
  available: boolean; mailConfigured: boolean; enabled: boolean;
  missing: string[];
  cron: string; zone: string;
  counts: { pending: number; active: number; unsubscribed: number };
  lastRun?: {
    ranAt: string; outcome: 'sent' | 'gate_unmet' | 'off'; reason?: string;
    sent: number; nothingNew: number; failed: number; pendingDeleted: number; unsubscribedDeleted: number;
  };
  gate: GateState;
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
