import type { DocumentDetail, ImpactNote, Meta, Profile, SearchHit, SiteChange, View } from './types';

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
  const data = parseJson(text) as { error?: string } | undefined;
  if (!res.ok) {
    if (UNAVAILABLE.has(res.status)) throw new ApiError(res.status, data?.error ?? SERVER_STARTING);
    throw new ApiError(res.status, data?.error ?? `Request failed (${res.status})`);
  }
  if (text && data === undefined) throw new ApiError(res.status, 'The server sent a reply that is not data. Try again in a minute.');
  return data as T;
}

const profileParam = (p?: Profile) => (p && p.entityType ? `profile=${encodeURIComponent(JSON.stringify(p))}` : '');

/** Most rows the site-wide change feed is asked for. */
/** The most register changes the server returns in one reply (its limit is 200). */
export const CHANGES_LIMIT = 200;

export const api = {
  meta: () => request<Meta>('/api/meta'),
  view: (p?: Profile) => request<View>(`/api/view?${profileParam(p)}`),
  document: (code: string, p?: Profile) => request<DocumentDetail>(`/api/documents/${encodeURIComponent(code)}?${profileParam(p)}`),
  /** Register changes after `since` (an instant), newest first, for the documents that apply to the profile (all without one). */
  changes: (since: string, p?: Profile, limit = CHANGES_LIMIT) => {
    const profile = profileParam(p);
    return request<SiteChange[]>(`/api/changes?since=${encodeURIComponent(since)}&limit=${limit}${profile ? `&${profile}` : ''}`);
  },
  impact: (code: string, p?: Profile) => request<ImpactNote>(`/api/documents/${encodeURIComponent(code)}/impact?${profileParam(p)}`),
  search: (q: string) => request<SearchHit[]>(`/api/search?q=${encodeURIComponent(q)}`),
};
