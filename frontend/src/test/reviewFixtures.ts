import type { ReviewItem } from '../api/admin';

/** A review queue item with every required field. */
export function reviewItem(i: Partial<ReviewItem> = {}): ReviewItem {
  return {
    code: 'o1', documentCode: 'md-1', documentTitle: 'KYC Directions', para: '12', title: 'Keep records', source: 'ai',
    reviewState: 'unchecked', quoteVerified: false, functions: [], dutyType: 'records', classifiedBy: 'ai', penalisedTheme: false,
    steps: [], dueText: 'Undated: check para 12', applicabilityFrom: 'inherited', documentApplicability: { attr: 'entityType', in: ['NBFC'] },
    documentStatusKind: 'IN_FORCE', paragraphs: [], textStored: false, reportsNew: 0, reportsTotal: 0, ...i,
  };
}
