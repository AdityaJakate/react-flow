import { Link } from 'react-router-dom';
import type { ApplicabilityFrom } from '../api/types';

export const WHO_IT_COVERS: Record<ApplicabilityFrom, string> = {
  inherited: 'Inherited from the document',
  editor: 'Set by an editor',
  carve_out: "Narrowed by RBI's own text, confirmed by an editor",
};

/** The words for where the rule comes from; a kind this app doesn't know reads as an editor's. */
const coversText = (from: ApplicabilityFrom) => WHO_IT_COVERS[from] ?? WHO_IT_COVERS.editor;

/** "Who it covers: inherited from the document". */
export const whoItCoversLine = (from: ApplicabilityFrom) => `Who it covers: ${coversText(from).charAt(0).toLowerCase()}${coversText(from).slice(1)}`;

/** The quiet line on a reader's duty card. Older servers don't say, so nothing shows. */
export function WhoItCoversLine({ from }: { from?: ApplicabilityFrom }) {
  return from ? <p className="small muted who-covers">{whoItCoversLine(from)}</p> : null;
}

/** The side panel's answer: inherited links to the document, where its "why it applies" callout sits at the top. */
export function WhoItCoversFact({ from, documentLink }: { from: ApplicabilityFrom; documentLink: string }) {
  return (
    <span className="fact-line">
      {coversText(from)}
      {from === 'inherited' && <Link to={documentLink}>See why<span className="sr-only"> it applies, on the document</span></Link>}
    </span>
  );
}
