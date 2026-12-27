import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import type { Profile } from '../../api/types';

const KEY = 'rbi.profile';

function fromUrl(): Profile | undefined {
  const p = new URLSearchParams(window.location.search).get('p');
  if (!p) return undefined;
  try { return JSON.parse(decodeURIComponent(escape(atob(p)))); } catch { return undefined; }
}

function load(): Profile | undefined {
  const url = fromUrl();
  if (url?.entityType) { localStorage.setItem(KEY, JSON.stringify(url)); return url; }
  try { const s = localStorage.getItem(KEY); return s ? JSON.parse(s) : undefined; } catch { return undefined; }
}

/** The entity type this browser picked, read straight from storage, for code outside React such as click counts. */
export function savedEntityType(): string | undefined {
  try { return (JSON.parse(localStorage.getItem(KEY) ?? 'null') as Profile | null)?.entityType || undefined; } catch { return undefined; }
}

export function shareLink(p: Profile): string {
  const enc = btoa(unescape(encodeURIComponent(JSON.stringify(p))));
  return `${window.location.origin}/overview?p=${enc}`;
}

type Ctx = { profile?: Profile; setProfile: (p?: Profile) => void };
const ProfileContext = createContext<Ctx>({ setProfile: () => {} });

/** The visitor's entity profile. Kept in the browser only; no account needed. */
export function ProfileProvider({ children }: { children: ReactNode }) {
  const [profile, set] = useState<Profile | undefined>(load);
  const setProfile = useCallback((p?: Profile) => {
    if (p) localStorage.setItem(KEY, JSON.stringify(p)); else localStorage.removeItem(KEY);
    set(p);
  }, []);
  const value = useMemo(() => ({ profile, setProfile }), [profile, setProfile]);
  return <ProfileContext.Provider value={value}>{children}</ProfileContext.Provider>;
}

export const useProfile = () => useContext(ProfileContext);
