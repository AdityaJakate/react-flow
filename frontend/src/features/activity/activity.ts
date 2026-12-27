import { request } from '../../api/client';
import { savedEntityType } from '../profile/profile';

export type ClickAction = 'OPEN_DOCUMENT' | 'OPEN_TAB' | 'OPEN_RBI';

const KEY = 'rbi.openedToday';

/** Today's date in India, the same day the server counts by. */
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date());

/** Remembers what this browser opened today. The list stays in the browser; only the yes or no is sent. */
function firstOpenToday(code: string): boolean {
  try {
    const saved = JSON.parse(localStorage.getItem(KEY) ?? 'null') as { day: string; codes: string[] } | null;
    const day = today();
    const codes = saved?.day === day ? saved.codes : [];
    if (codes.includes(code)) return false;
    localStorage.setItem(KEY, JSON.stringify({ day, codes: [...codes, code] }));
    return true;
  } catch {
    return false; // Storage is blocked. Counting too few people is better than counting one person many times.
  }
}

/**
 * Adds one to the editors' totals. Nothing that identifies the visitor is sent: only the entity type they picked on
 * this site, if any, so editors can see what each kind of reader reads.
 */
export function countClick(action: ClickAction, documentCode: string, tab?: string): void {
  const firstToday = action === 'OPEN_DOCUMENT' && firstOpenToday(documentCode);
  const entityType = savedEntityType();
  request('/api/activity', { method: 'POST', body: JSON.stringify({ action, documentCode, tab, firstToday, entityType }), keepalive: true })
    .catch(() => { /* A missed count must never disturb someone reading. */ });
}
