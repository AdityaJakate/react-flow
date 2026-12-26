import type { RbiReturn, ReturnDuty } from '../../api/types';

export const RETURNS_NOTE = "RBI's list gives no due dates. Check the paragraph for when each is due.";

/** RBI's own footnote marks on its list, in RBI's words. */
export const FOOTNOTES: Record<string, string> = {
  '@': 'RBI: Master Directions will be issued soon.',
  '**': 'RBI: IFSC Banking Units (IBUs) report as per circular issued by IFSCA.',
};

export const footnoteText = (mark?: string) => (mark ? FOOTNOTES[mark] ?? `RBI's note: ${mark}` : undefined);

/** The page's subtitle: for the reader's entity type, or for every group. */
export function returnsSubtitle(entityType?: string): string {
  return entityType
    ? `Returns RBI lists for ${entityType}s, with the duties here that name each one.`
    : 'Returns RBI lists for every entity group, with the duties here that name each one.';
}

/** Link to a duty's card on its document's Obligations tab. */
export const dutyLink = (d: Pick<ReturnDuty, 'code' | 'documentCode'>) =>
  `/documents/${encodeURIComponent(d.documentCode)}?tab=obligations#ob-${encodeURIComponent(d.code)}`;

/** The first `first` duties and how many more there are. */
export function dutiesShown(duties: ReturnDuty[], first = 2) {
  return { shown: duties.slice(0, first), more: Math.max(0, duties.length - first) };
}

/** What the table's search box looks through. */
export const returnSearchText = (r: RbiReturn) =>
  [r.name, r.code, r.frequency, r.filer, r.mode, r.department, ...r.duties.map((d) => d.title)].filter(Boolean).join(' ');
