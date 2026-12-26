import { SourceTag } from './SourceTag';

export const quoteHeading = (para?: string) => (para ? `RBI's text, para ${para}` : "RBI's text");

/** RBI's own words for a duty, with the paragraph they come from. The server only sends quotes it has checked. */
export function RbiQuote({ quote, para, verified }: { quote?: string; para?: string; verified?: boolean }) {
  if (!quote) return null;
  return (
    <>
      <h3 className="sub quote-head">{quoteHeading(para)}{verified && <SourceTag tag={{ kind: 'RBI_TEXT' }} />}</h3>
      <blockquote>{quote}</blockquote>
    </>
  );
}
