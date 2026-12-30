import { ApiError, profileParam } from '../../api/client';
import { isoDay } from '../../api/format';
import type { Obligation, Profile } from '../../api/types';
import { isAiUnchecked } from '../../components/SourceTag';
import type { Scope } from '../scope/scope';

export type ExportKind = 'csv' | 'ics';

export const EXPORTS: Record<ExportKind, { label: string; sub: string; path: string; done: string; name: string; ext: string }> = {
  csv: { label: 'Excel (CSV)', sub: 'Every duty shown, one row each. Opens in Excel.', path: '/api/export/register.csv',
    done: 'Excel file downloaded', name: 'rbi-simplify-register', ext: 'csv' },
  ics: { label: 'Calendar (.ics)', sub: 'Fixed due dates and takes-effect dates, as all-day events.', path: '/api/export/calendar.ics',
    done: 'Calendar file downloaded', name: 'rbi-simplify-dates', ext: 'ics' },
};

export type ExportSettings = { profile?: Profile; scope: Scope };

/** What the menu says about what the files leave out. The server leaves them out whatever is asked. */
export const EXPORT_GATING_LINE = 'AI drafts are left out. Dated returns, prohibitions and board approvals reach the calendar only once an editor has checked them.';

/**
 * The download address for the page's settings. "All" sends no answers, as the register does. AI drafts never go in:
 * includeUncheckedAi=false still goes along, for servers from before that was the rule.
 */
export function exportPath(kind: ExportKind, { profile, scope }: ExportSettings): string {
  const mine = scope === 'mine' && !!profile?.entityType;
  const parts = [mine ? profileParam(profile) : '', `scope=${mine ? 'mine' : 'all'}`, 'includeUncheckedAi=false'];
  return `${EXPORTS[kind].path}?${parts.filter(Boolean).join('&')}`;
}

/** The name to save under when the server gives none: "rbi-simplify-register-2026-12-26.csv". */
export const exportFilename = (kind: ExportKind, today = new Date()) => `${EXPORTS[kind].name}-${isoDay(today)}.${EXPORTS[kind].ext}`;

/** How many register rows the file would hold: AI drafts never go in. */
export function exportRowCount(obligations: Pick<Obligation, 'sourceTag'>[]): number {
  return obligations.filter((o) => !isAiUnchecked(o)).length;
}

export function exportErrorText(error: unknown): string {
  return error instanceof ApiError && error.status === 429
    ? 'Too many downloads in a short time. Try again in a minute.'
    : "Couldn't make the file. Try again.";
}

const REVOKE_AFTER_MS = 30_000;

/** Hands a downloaded file to the browser to save. */
export function saveFile(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  // Some browsers (Safari) read the blob after click() returns, so it is let go a little later.
  setTimeout(() => URL.revokeObjectURL(url), REVOKE_AFTER_MS);
}
