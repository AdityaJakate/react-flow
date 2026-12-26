import { expect, it } from 'vitest';
import type { FaqSearchItem } from '../../api/types';
import { faqFromLine, faqHref, faqSourceTag, moreFaqsText } from './faq';

const page = { externalId: '179', title: 'Asset Reconstruction Companies', url: 'https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179', readOn: '2026-12-26' };
const item = (links: FaqSearchItem['links']): FaqSearchItem => ({ id: 1, question: 'Q?', answer: 'A.', faq: page, links });

it("tags RBI's own citations as RBI text and topic links as our mapping", () => {
  expect(faqSourceTag({ kind: 'rbi_cites' })).toEqual({ kind: 'RBI_TEXT' });
  expect(faqSourceTag({ kind: 'our_mapping' })).toEqual({ kind: 'OUR_MAPPING' });
});

it('says which FAQ page an answer is from, with its dates', () => {
  expect(faqFromLine({ ...page, issuedOn: '2025-01-01', readOn: '2026-12-22' }))
    .toBe("From RBI's FAQs on Asset Reconstruction Companies, issued 1 Jan 2025, read on 22 Dec 2026");
  expect(faqFromLine(page)).toBe("From RBI's FAQs on Asset Reconstruction Companies, read on 26 Dec 2026");
});

it('counts the rest', () => {
  expect(moreFaqsText(1)).toBe('1 more RBI FAQ');
  expect(moreFaqsText(2)).toBe('2 more RBI FAQs');
});

it('leads a search result to its first paragraph, else its document, else RBI', () => {
  const doc = { documentCode: 'md-12930', documentTitle: 'ARC Directions', kind: 'rbi_cites' as const, label: 'RBI text' };
  expect(faqHref(item([doc, { ...doc, para: '18' }]))).toBe('/documents/md-12930?tab=full#para-18');
  expect(faqHref(item([doc]))).toBe('/documents/md-12930');
  expect(faqHref(item([]))).toBe(page.url);
});
