import { request } from './client';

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
