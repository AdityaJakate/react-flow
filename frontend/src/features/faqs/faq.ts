import { fmtDate } from '../../api/format';
import type { FaqDocumentLink, FaqLink, FaqPage, FaqSearchItem, SourceTag } from '../../api/types';
import { paraUrl } from '../reader/reader';

/** FAQs shown under a paragraph before "N more RBI FAQs". */
export const FAQS_SHOWN = 2;

/** RBI's FAQ names this text ("RBI text"), or we linked it by topic ("Our mapping"). */
export const faqSourceTag = (link: Pick<FaqLink, 'kind'>): SourceTag => ({ kind: link.kind === 'rbi_cites' ? 'RBI_TEXT' : 'OUR_MAPPING' });

/** "From RBI's FAQs on {title}, issued 1 Jan 2025, read on 22 Dec 2026" */
export function faqFromLine(page: Pick<FaqPage, 'title' | 'issuedOn' | 'readOn'>): string {
  return [`From RBI's FAQs on ${page.title}`, page.issuedOn && `issued ${fmtDate(page.issuedOn)}`, `read on ${fmtDate(page.readOn)}`]
    .filter(Boolean).join(', ');
}

/** "1 more RBI FAQ", "2 more RBI FAQs" */
export const moreFaqsText = (n: number) => `${n} more RBI ${n === 1 ? 'FAQ' : 'FAQs'}`;

/**
 * Where a search result leads: the first paragraph it is linked to, else its document, else RBI's FAQ page. `link` is
 * the link followed (absent for RBI's page), so the result can say when it was matched by topic.
 */
export function faqTarget(item: Pick<FaqSearchItem, 'links' | 'faq'>): { href: string; link?: FaqDocumentLink } {
  const withPara = item.links.find((l) => l.para);
  if (withPara) return { href: paraUrl('', withPara.documentCode, withPara.para!), link: withPara };
  const doc = item.links[0];
  return doc ? { href: `/documents/${encodeURIComponent(doc.documentCode)}`, link: doc } : { href: item.faq.url };
}

export const faqHref = (item: Pick<FaqSearchItem, 'links' | 'faq'>) => faqTarget(item).href;
