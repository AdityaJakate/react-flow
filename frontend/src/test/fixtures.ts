import type { DocumentSummary, Obligation } from '../api/types';

/** Test data with every required field, so each test only spells out what it is about. */
export function obligation(o: Partial<Obligation> = {}): Obligation {
  return {
    code: 'o1', documentCode: 'md-1', documentTitle: 'KYC Directions', title: 'Keep records', steps: [], priority: 'Medium',
    live: true, sourceTag: { kind: 'RBI_TEXT' }, ...o,
  };
}

export function documentSummary(d: Partial<DocumentSummary> = {}): DocumentSummary {
  return {
    code: 'md-1', type: 'Master Direction', title: 'KYC Directions', issuedOn: '2025-11-28', applies: true,
    status: 'In force', statusKind: 'IN_FORCE', live: true, ...d,
  };
}
