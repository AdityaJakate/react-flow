import type { EntityTypeClicks } from '../../api/admin';

/** The entity type filter's value for visitors who haven't picked a type, as the API takes it. */
export const NOT_PICKED = 'none';
export const NOT_PICKED_NAME = 'Not picked yet';

/** How the page words its numbers for everyone, one entity type, or visitors with none. */
export type Audience = { note?: string; mostRead: string; empty: string; showDocuments: string };

/** `entityType` as the filter holds it: undefined for everyone, 'none', or a code with its name. */
export function audience(entityType?: string, name?: string): Audience {
  if (!entityType) {
    return { mostRead: 'Most read', empty: 'Nobody opened a document in this period.', showDocuments: 'Show documents read by everyone' };
  }
  if (entityType === NOT_PICKED) {
    return {
      note: "Counts only readers who haven't picked an entity type.",
      mostRead: "Most read by readers who haven't picked a type",
      empty: "No reader without an entity type opened a document in this period.",
      showDocuments: "Show documents read by readers who haven't picked a type",
    };
  }
  const who = name ?? entityType;
  return {
    note: `Counts only readers who picked ${who} on this site.`,
    mostRead: `Most read by ${who} readers`,
    empty: `No ${who} reader opened a document in this period.`,
    showDocuments: `Show documents read by ${who} readers`,
  };
}

/** "Today", "7 days", "1 year", "All time": a period of the By entity type table and the page's period switch. */
export const periodLabel = (days: number) => (days === 0 ? 'All time' : days === 1 ? 'Today' : days === 365 ? '1 year' : `${days} days`);

/** The server's order (most people first), with visitors who haven't picked a type moved to the end. */
export const entityRowsInOrder = (rows: EntityTypeClicks[]) =>
  [...rows.filter((r) => r.entityType !== null), ...rows.filter((r) => r.entityType === null)];

export type EntityMeasure = 'people' | 'opens' | 'rbiClicks';
export const MEASURES: { value: EntityMeasure; label: string }[] = [
  { value: 'people', label: 'People' }, { value: 'opens', label: 'Opens' }, { value: 'rbiClicks', label: 'RBI clicks' },
];
