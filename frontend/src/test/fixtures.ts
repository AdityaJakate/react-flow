import type { DocumentSummary, ImpactNote, ImpactSignal, MatchReason, Obligation } from '../api/types';

/** Test data with every required field, so each test only spells out what it is about. */
export function obligation(o: Partial<Obligation> = {}): Obligation {
  return {
    code: 'o1', documentCode: 'md-1', documentTitle: 'KYC Directions', title: 'Keep records', steps: [], functions: [], dutyType: 'records', classifiedBy: 'rules', penalisedTheme: false,
    live: true, sourceTag: { kind: 'RBI_TEXT' }, ...o,
  };
}

export function documentSummary(d: Partial<DocumentSummary> = {}): DocumentSummary {
  return {
    code: 'md-1', type: 'Master Direction', title: 'KYC Directions', issuedOn: '2025-11-28', applies: true,
    status: 'In force', statusKind: 'IN_FORCE', live: true, ...d,
  };
}

export function matchReason(r: Partial<MatchReason> = {}): MatchReason {
  return { attr: 'activities', question: 'What you do', yourAnswer: 'Gold loans', ruleNeeds: 'Includes: Gold loans', met: true, scope: 'document', ...r };
}

const noSignal = (): ImpactSignal => ({ found: false, tag: { kind: 'OUR_MAPPING' }, basis: [] });

export function impactNote(n: Partial<ImpactNote> = {}): ImpactNote {
  return {
    document: documentSummary({ code: 'n-1', type: 'Notification', title: 'Gold Loan Amendment Directions, 2026', refNo: 'RBI/2026-27/330', issuedOn: '2026-12-22' }),
    amends: [], effectiveDates: { paragraphs: [], takesEffect: [] }, matchReasons: [], answersUsed: [],
    textChanges: { comparisons: [], reason: 'No earlier text stored to compare' },
    obligations: { added: [], changed: [], retired: [] },
    boardApproval: noSignal(), reportingToRbi: noSignal(),
    aiParts: false, summary: [], generatedOn: '2026-12-26', disclaimer: 'Draft, not a compliance determination.', ...n,
  };
}
