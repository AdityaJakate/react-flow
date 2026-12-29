import type {
  CrosswalkResult, DefinedTermRef, DigestAvailability, DigestConfirmResult, DocumentDetail, EntityGroup, ErrorReportRequest, FaqSearchResult, ImpactNote,
  Meta, ParagraphHistory, PenaltiesResult, Profile, PublicAccuracy, ReportReceipt, ReportTracking, ReturnsResult, ReviewCoverage, SearchHit, SiteChange, View,
} from './types';

export class ApiError extends Error {
  constructor(public status: number, message: string) { super(message); }
}

function readCookie(name: string): string | undefined {
  return document.cookie.split('; ').find((c) => c.startsWith(name + '='))?.split('=')[1];
}

async function ensureCsrf(): Promise<string> {
  let token = readCookie('XSRF-TOKEN');
  if (!token) {
    await fetch('/api/auth/csrf', { credentials: 'same-origin' });
    token = readCookie('XSRF-TOKEN');
  }
  return token ?? '';
}

// Statuses a proxy returns while the API is starting, restarting or unreachable.
const UNAVAILABLE = new Set([502, 503, 504]);
export const SERVER_STARTING = 'The server is not answering yet. It may still be starting, so try again in a minute.';
const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** Parses a body as JSON, or returns undefined when it is empty or not JSON (such as a proxy's HTML error page). */
function parseJson(text: string): unknown {
  if (!text) return undefined;
  try { return JSON.parse(text); } catch { return undefined; }
}

export async function request<T>(path: string, init: RequestInit = {}, retries = 3): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  if (method !== 'GET') headers.set('X-XSRF-TOKEN', await ensureCsrf());
  let res: Response;
  try {
    res = await fetch(path, { ...init, headers, credentials: 'same-origin' });
  } catch {
    if (method === 'GET' && retries > 0) { await wait(2000); return request<T>(path, init, retries - 1); }
    throw new ApiError(0, 'Could not reach the server. Check your connection and try again.');
  }
  // A GET is safe to repeat, so give a starting server a few more seconds before giving up.
  if (UNAVAILABLE.has(res.status) && method === 'GET' && retries > 0) {
    await wait(2000);
    return request<T>(path, init, retries - 1);
  }
  const text = await res.text();
  const data = parseJson(text) as { error?: string; message?: string } | undefined;
  if (!res.ok) {
    // Read either field: the API sends the same text as both "error" (older pages read it) and "message" (newer ones do),
    // and a body from elsewhere may carry only one.
    const problem = data?.error ?? data?.message;
    if (UNAVAILABLE.has(res.status)) throw new ApiError(res.status, problem ?? SERVER_STARTING);
    throw new ApiError(res.status, problem ?? `Request failed (${res.status})`);
  }
  if (text && data === undefined) throw new ApiError(res.status, 'The server sent a reply that is not data. Try again in a minute.');
  return data as T;
}

/** A file the server sends to save, with the name it gave. */
export type DownloadedFile = { blob: Blob; filename?: string };

/** The file name in a Content-Disposition header (`attachment; filename="a.csv"`), or undefined. */
export function filenameOf(disposition: string | null): string | undefined {
  const m = disposition?.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i);
  return m ? decodeURIComponent(m[1]) : undefined;
}

/** Fetches a file as a blob. Errors are ApiErrors with the status, so a caller can tell a 429 from the rest. */
export async function download(path: string): Promise<DownloadedFile> {
  let res: Response;
  try {
    res = await fetch(path, { credentials: 'same-origin' });
  } catch {
    throw new ApiError(0, 'Could not reach the server. Check your connection and try again.');
  }
  if (!res.ok) {
    const data = parseJson(await res.text()) as { error?: string } | undefined;
    throw new ApiError(res.status, data?.error ?? `Request failed (${res.status})`);
  }
  return { blob: await res.blob(), filename: filenameOf(res.headers.get('Content-Disposition')) };
}

export const profileParam = (p?: Profile) => (p && p.entityType ? `profile=${encodeURIComponent(JSON.stringify(p))}` : '');

/** A query string from the parts that have a value: `{ a: '1', b: undefined }` → "a=1". */
export function query(parts: Record<string, string | undefined>): string {
  return Object.entries(parts).filter(([, v]) => v).map(([k, v]) => `${k}=${encodeURIComponent(v!)}`).join('&');
}

const withQuery = (path: string, qs: string) => (qs ? `${path}?${qs}` : path);

/** The returns calendar for the profile (every return with one when there is none). */
export const returnsCalendarPath = (p?: Profile) => `/api/export/returns.ics${p?.entityType ? `?${profileParam(p)}` : ''}`;

export type PenaltyFilter = { entityGroup?: EntityGroup; theme?: string };

/** The most register changes the server returns in one reply (its limit is 200). */
export const CHANGES_LIMIT = 200;

export const api = {
  meta: () => request<Meta>('/api/meta'),
  view: (p?: Profile) => request<View>(`/api/view?${profileParam(p)}`),
  /** `asOn` (YYYY-MM-DD): work the document out as on that day; today when left out. */
  document: (code: string, p?: Profile, asOn?: string) =>
    request<DocumentDetail>(withQuery(`/api/documents/${encodeURIComponent(code)}`, [profileParam(p), query({ asOn })].filter(Boolean).join('&'))),
  /** Register changes after `since` (an instant), newest first, for the documents that apply to the profile (all without one). */
  changes: (since: string, p?: Profile, limit = CHANGES_LIMIT) => {
    const profile = profileParam(p);
    return request<SiteChange[]>(`/api/changes?since=${encodeURIComponent(since)}&limit=${limit}${profile ? `&${profile}` : ''}`);
  },
  impact: (code: string, p?: Profile) => request<ImpactNote>(`/api/documents/${encodeURIComponent(code)}/impact?${profileParam(p)}`),
  search: (q: string) => request<SearchHit[]>(`/api/search?q=${encodeURIComponent(q)}`),
  digest: () => request<DigestAvailability>('/api/digest'),
  /**
   * 202 with no body for any well-formed request: it never says whether the address is known. `termsVersion`: the
   * short terms the visitor was shown (newer servers keep it on the subscription; older ones ignore it).
   */
  subscribe: (email: string, profile: Profile, termsVersion?: string) =>
    request<void>('/api/digest/subscribe', { method: 'POST', body: JSON.stringify({ email, profile, ...(termsVersion ? { termsVersion } : {}) }) }),
  confirmDigest: (token: string) => request<DigestConfirmResult>(`/api/digest/confirm?token=${encodeURIComponent(token)}`, { method: 'POST' }),
  stopDigest: (token: string) => request<Record<string, never>>(`/api/digest/unsubscribe?token=${encodeURIComponent(token)}`, { method: 'POST' }),
  reviewCoverage: () => request<ReviewCoverage[]>('/api/review-coverage'),
  /** Newer servers answer with a tracking token; older ones with nothing. */
  report: (r: ErrorReportRequest) => request<ReportReceipt | undefined>('/api/reports', { method: 'POST', body: JSON.stringify(r) }),
  /** Where a report is, by its tracking token. 404: no such report (or its record is gone). */
  reportStatus: (token: string) => request<ReportTracking>(`/api/reports/${encodeURIComponent(token)}`),
  crosswalk: (q: string, limit = 50) => request<CrosswalkResult>(`/api/crosswalk?q=${encodeURIComponent(q)}&limit=${limit}`),
  returns: (p?: Profile) => request<ReturnsResult>(`/api/returns?${profileParam(p)}`),
  penalties: (f: PenaltyFilter = {}) => request<PenaltiesResult>(withQuery('/api/penalties', query(f))),
  /** Searches RBI's FAQs. A blank `q` returns no questions. */
  faqs: (q: string, limit = 20) => request<FaqSearchResult>(`/api/faqs?${query({ q, limit: String(limit) })}`),
  /** Phase 3 (E3): every version of one paragraph, by its version address ("c2/5.2"). */
  paragraphHistory: (code: string, address: string) =>
    request<ParagraphHistory>(`/api/documents/${encodeURIComponent(code)}/paragraphs/history?${query({ address })}`),
  /** Phase 3 (E8): the public accuracy figures. 404 on an older server. */
  accuracy: () => request<PublicAccuracy>('/api/accuracy'),
  /** Phase 3 (E5): the document's defined terms. A bare list or `{ terms }`; 404 on an older server. */
  terms: (code: string) => request<DefinedTermRef[] | { terms?: DefinedTermRef[] }>(`/api/documents/${encodeURIComponent(code)}/terms`),
  download,
};
