import { useCallback, useState, useSyncExternalStore } from 'react';
import {
  FOLLOWING_KEY, addFollow, parseFollowing, removeFollow, sameTarget, type AddResult, type FollowItem, type FollowTarget,
} from '../features/following/following';

/** Every hook in this tab hears a change at once; other tabs hear it through the storage event. */
const listeners = new Set<() => void>();
const notify = () => listeners.forEach((l) => l());

function subscribe(listener: () => void) {
  listeners.add(listener);
  const onStorage = (e: StorageEvent) => { if (e.key === null || e.key === FOLLOWING_KEY) listener(); };
  window.addEventListener('storage', onStorage);
  return () => { listeners.delete(listener); window.removeEventListener('storage', onStorage); };
}

function readRaw(): string | null {
  try { return window.localStorage.getItem(FOLLOWING_KEY); } catch { return null; }
}

// The snapshot must be the same array while the stored text is the same.
let cached: { raw: string | null; items: FollowItem[] } = { raw: null, items: [] };
function snapshot(): FollowItem[] {
  const raw = readRaw();
  if (raw !== cached.raw) cached = { raw, items: parseFollowing(raw) };
  return cached.items;
}

function save(items: FollowItem[]): boolean {
  try {
    window.localStorage.setItem(FOLLOWING_KEY, JSON.stringify(items));
  } catch {
    return false;
  }
  notify();
  return true;
}

/** Whether this browser lets the site keep a list at all (it may not, with storage blocked). */
export function storageWorks(): boolean {
  try {
    const probe = `${FOLLOWING_KEY}.probe`;
    window.localStorage.setItem(probe, '1');
    window.localStorage.removeItem(probe);
    return true;
  } catch {
    return false;
  }
}

export type FollowInput = Omit<FollowItem, 'since'>;
export type FollowOutcome = AddResult['outcome'] | 'blocked';

/**
 * What this browser follows: documents and themes, kept in localStorage only (no account, nothing sent to the server),
 * up to 50 items. Where storage is blocked, `available` is false and nothing can be followed.
 */
export function useWatchlist() {
  const items = useSyncExternalStore(subscribe, snapshot, snapshot);
  const [available] = useState(storageWorks);
  const isFollowing = useCallback((t: FollowTarget) => items.some((i) => sameTarget(i, t)), [items]);
  const follow = useCallback((input: FollowInput, now = new Date()): FollowOutcome => {
    const result = addFollow(snapshot(), { ...input, since: now.toISOString() });
    if (result.outcome === 'added' && !save(result.list)) return 'blocked';
    return result.outcome;
  }, []);
  const unfollow = useCallback((t: FollowTarget) => { save(removeFollow(snapshot(), t)); }, []);
  /** Puts back an item just removed, with the date it was first followed. */
  const restore = useCallback((item: FollowItem) => {
    const result = addFollow(snapshot(), item);
    if (result.outcome === 'added') save(result.list);
  }, []);
  return { items, available, isFollowing, follow, unfollow, restore };
}
