import type { DefinedTermRef } from '../api/types';
import { TermText } from '../features/definitions/DefinedTerm';
import { addressText, SourceTag } from './SourceTag';

/**
 * "RBI's text, Ch IV, 2(1)(b)" or "RBI's text, para 5.1" from the clause address when the server sends one, so the
 * chapter shows where paragraph numbers repeat; else "RBI's text, para 12" from the citation.
 */
export const quoteHeading = (para?: string, address?: string) => {
  const where = addressText(address) ?? (para ? `para ${para}` : undefined);
  return where ? `RBI's text, ${where}` : "RBI's text";
};

/** RBI's own words for a duty, with the paragraph they come from. The server only sends quotes it has checked. */
export function RbiQuote({ quote, para, address, verified, terms }: {
  quote?: string; para?: string; address?: string; verified?: boolean;
  /** Phase 3: the defined terms the quote uses, each a button that opens its definition. */
  terms?: DefinedTermRef[];
}) {
  if (!quote) return null;
  return (
    <>
      <h3 className="sub quote-head">{quoteHeading(para, address)}{verified && <SourceTag tag={{ kind: 'RBI_TEXT' }} />}</h3>
      <blockquote><TermText text={quote} terms={terms} /></blockquote>
    </>
  );
}
