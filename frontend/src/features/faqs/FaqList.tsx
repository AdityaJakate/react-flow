import { useEffect, useId, useRef, useState } from 'react';
import type { LinkedFaq } from '../../api/types';
import { SourceTag } from '../../components/SourceTag';
import { TextButton } from '../../components/ui';
import { useDisclosure } from '../../hooks/useDisclosure';
import { FAQS_SHOWN, faqFromLine, faqSourceTag, moreFaqsText } from './faq';

/** One RBI question: a button that opens RBI's answer, where it came from, and why it is linked here. */
export function FaqDisclosure({ faq, showMatch = false }: { faq: LinkedFaq; showMatch?: boolean }) {
  const { open, triggerProps, panelId } = useDisclosure();
  const topic = faq.link.kind === 'our_mapping';
  return (
    <div className="faq">
      <div className="faq-head">
        <button type="button" className="text-btn faq-toggle" {...triggerProps}>RBI FAQ: {faq.question}</button>
        <SourceTag tag={faqSourceTag(faq.link)} />
        {topic && <span className="sr-only">linked by topic</span>}
      </div>
      <div id={panelId} className="faq-answer" hidden={!open}>
        <p className="faq-text">{faq.answer}</p>
        <p className="small muted">
          <a href={faq.faq.url} target="_blank" rel="noopener noreferrer">{faqFromLine(faq.faq)}<span className="sr-only"> (opens RBI's website)</span></a>
        </p>
        {showMatch && <p className="small muted">{faq.link.matchedOn}</p>}
      </div>
    </div>
  );
}

/** RBI's FAQs on a paragraph or a document: the first two, then a button for the rest. */
export function FaqList({ faqs, showMatch = false }: { faqs?: LinkedFaq[]; showMatch?: boolean }) {
  const [all, setAll] = useState(false);
  const firstMore = useRef<HTMLDivElement>(null);
  useEffect(() => { if (all) firstMore.current?.querySelector('button')?.focus(); }, [all]);
  if (!faqs?.length) return null;
  const shown = all ? faqs : faqs.slice(0, FAQS_SHOWN);
  const more = faqs.length - FAQS_SHOWN;
  return (
    <div className="faqs">
      {shown.map((f, i) => (
        <div key={f.id} ref={i === FAQS_SHOWN ? firstMore : undefined}><FaqDisclosure faq={f} showMatch={showMatch} /></div>
      ))}
      {more > 0 && !all && <TextButton className="small" onClick={() => setAll(true)}>{moreFaqsText(more)}</TextButton>}
    </div>
  );
}

/** FAQs linked to the document as a whole: RBI names it but no paragraph we hold, or we matched it by topic. */
export function DocumentFaqs({ faqs }: { faqs?: LinkedFaq[] }) {
  const headingId = useId();
  if (!faqs?.length) return null;
  return (
    <section className="document-faqs" aria-labelledby={headingId}>
      <h2 className="sub" id={headingId}>RBI FAQs on this document</h2>
      <FaqList faqs={faqs} showMatch />
    </section>
  );
}
