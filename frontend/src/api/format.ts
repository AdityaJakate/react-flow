const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

export function fmtDate(iso?: string): string {
  if (!iso) return '';
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  return `${d} ${MONTHS[m - 1]} ${y}`;
}

const pad2 = (n: number) => String(n).padStart(2, '0');

/** "07:30", in the reader's local time. */
export function fmtTime(iso?: string): string {
  if (!iso) return '';
  const d = new Date(iso);
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
}

/** "26 Dec 2026, 07:30", or "26 Dec, 07:30" without the year, in the reader's local time. */
export function fmtDateTime(iso?: string, { year = true }: { year?: boolean } = {}): string {
  if (!iso) return '';
  const d = new Date(iso);
  return `${d.getDate()} ${MONTHS[d.getMonth()]}${year ? ` ${d.getFullYear()}` : ''}, ${fmtTime(iso)}`;
}

const plural = (n: number, unit: string) => `${n} ${unit}${n === 1 ? '' : 's'}`;

/** "in 4 hours", "5 minutes ago", "in under a minute". Rounds to the nearest whole unit. */
export function fmtFromNow(iso: string, now = new Date()): string {
  const ms = new Date(iso).getTime() - now.getTime();
  const minutes = Math.round(Math.abs(ms) / 60_000);
  if (minutes < 1) return ms >= 0 ? 'in under a minute' : 'just now';
  const hours = Math.round(minutes / 60);
  const days = Math.round(minutes / 1440);
  const span = minutes < 60 ? plural(minutes, 'minute') : hours < 24 ? plural(hours, 'hour') : plural(days, 'day');
  return ms >= 0 ? `in ${span}` : `${span} ago`;
}

/** "12 sec", "3 min 5 sec", "1 hr 4 min". */
export function fmtDuration(ms: number): string {
  const sec = Math.round(Math.max(ms, 0) / 1000);
  if (sec < 1) return 'under 1 sec';
  if (sec < 60) return `${sec} sec`;
  const min = Math.floor(sec / 60);
  if (min < 60) return sec % 60 ? `${min} min ${sec % 60} sec` : `${min} min`;
  return min % 60 ? `${Math.floor(min / 60)} hr ${min % 60} min` : `${Math.floor(min / 60)} hr`;
}

export function daysFromToday(iso: string, today = new Date()): number {
  const t = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number);
  return Math.round((Date.UTC(y, m - 1, d) - t) / 86400000);
}

export function inLastDays(iso: string, days: number, today = new Date()): boolean {
  const n = daysFromToday(iso, today);
  return n <= 0 && n >= -days;
}

export function lakh(n?: number): string {
  return n == null ? '' : `₹${n.toLocaleString('en-IN', { maximumFractionDigits: 2 })} lakh`;
}

export const PRIORITY_ORDER: Record<string, number> = { High: 0, Medium: 1, Low: 2 };
