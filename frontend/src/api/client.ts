import type { DocumentDetail, Meta, Profile, SearchHit, View } from './types';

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

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  if (init.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
  if (method !== 'GET') headers.set('X-XSRF-TOKEN', await ensureCsrf());
  const res = await fetch(path, { ...init, headers, credentials: 'same-origin' });
  const text = await res.text();
  const data = text ? JSON.parse(text) : undefined;
  if (!res.ok) throw new ApiError(res.status, data?.error ?? `Request failed (${res.status})`);
  return data as T;
}

const profileParam = (p?: Profile) => (p && p.entityType ? `profile=${encodeURIComponent(JSON.stringify(p))}` : '');

export const api = {
  meta: () => request<Meta>('/api/meta'),
  view: (p?: Profile) => request<View>(`/api/view?${profileParam(p)}`),
  document: (code: string, p?: Profile) => request<DocumentDetail>(`/api/documents/${encodeURIComponent(code)}?${profileParam(p)}`),
  search: (q: string) => request<SearchHit[]>(`/api/search?q=${encodeURIComponent(q)}`),
};
