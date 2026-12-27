import { Link } from 'react-router-dom';
import type { ApplicabilityFrom } from '../api/types';

export const WHO_IT_COVERS: Record<ApplicabilityFrom, string> = {
  inherited: 'Inherited from the document',
  editor: 'Set by an editor',
};

/** "Who it covers: inherited from the document". */
export const whoItCoversLine = (from: ApplicabilityFrom) => `Who it covers: ${WHO_IT_COVERS[from].charAt(0).toLowerCase()}${WHO_IT_COVERS[from].slice(1)}`;

/** The quiet line on a reader's duty card. Older servers don't say, so nothing shows. */
export function WhoItCoversLine({ from }: { from?: ApplicabilityFrom }) {
  return from ? <p className="small muted who-covers">{whoItCoversLine(from)}</p> : null;
}

/** The side panel's answer: inherited links to the document, where its "why it applies" callout sits at the top. */
export function WhoItCoversFact({ from, documentLink }: { from: ApplicabilityFrom; documentLink: string }) {
  return (
    <span className="fact-line">
      {WHO_IT_COVERS[from]}
      {from === 'inherited' && <Link to={documentLink}>See why<span className="sr-only"> it applies, on the document</span></Link>}
    </span>
  );
}
