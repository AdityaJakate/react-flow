import { fmtDate } from '../../api/format';
import type { CrosswalkRow, CrosswalkSourceSummary, SourceTag } from '../../api/types';

/** Searches start from this many characters. */
export const MIN_QUERY = 2;
export const searchable = (q: string) => q.trim().length >= MIN_QUERY;

const plural = (n: number, one: string, many: string) => `${n.toLocaleString('en-IN')} ${n === 1 ? one : many}`;

/** "8 circulars found", or "Showing the first 50 of 120 circulars found" when the list is cut. */
export function foundText(total: number, shown: number): string {
  if (shown < total) return `Showing the first ${shown} of ${plural(total, 'circular', 'circulars')} found`;
  return `${plural(total, 'circular', 'circulars')} found`;
}

/** The latest of some YYYY-MM-DD dates. */
const latest = (dates: (string | undefined)[]) => dates.filter((d): d is string => !!d).sort().at(-1);

/** What the search covers, before anything is typed: "Search 140 old circulars from RBI's own lists, read on 26 Dec 2026." */
export function searchedLine(sources: CrosswalkSourceSummary[]): string {
  const rows = sources.reduce((n, s) => n + s.rows, 0);
  if (rows === 0) return 'No old circulars are loaded here yet.';
  const readOn = latest(sources.filter((s) => s.rows > 0).map((s) => s.readOn));
  return `Search ${plural(rows, 'old circular', 'old circulars')} from RBI's own lists${readOn ? `, read on ${fmtDate(readOn)}` : ''}.`;
}

/** One source in a line: "RBI's list of withdrawn circulars: 140 rows loaded, read 26 Dec 2026". */
export function sourceLine(s: CrosswalkSourceSummary): string {
  return `${s.sourceLabel}: ${plural(s.rows, 'row', 'rows')} loaded${s.readOn ? `, read ${fmtDate(s.readOn)}` : ''}`;
}

/** Where a row's destination comes from: RBI's own text (a Direction's repeal annex) or our mapping. List-only rows have none. */
export function destinationTag(row: Pick<CrosswalkRow, 'source'>): SourceTag | undefined {
  if (row.source === 'md_annex') return { kind: 'RBI_TEXT' };
  if (row.source === 'editor') return { kind: 'OUR_MAPPING' };
  return undefined;
}

/** "Para 3", or that RBI's list doesn't name one. */
export const paraText = (row: Pick<CrosswalkRow, 'toPara'>) => (row.toPara ? `Para ${row.toPara}` : "Paragraph not named in RBI's list");
