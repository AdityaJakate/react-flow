import { fmtDate } from '../api/format';

export const RBI_HOME = 'https://www.rbi.org.in';

/** The site footer's second line. */
export const SITE_INDEPENDENCE = 'RBI Simplify is independent of the Reserve Bank of India.';

/** "RBI text read on 22 Dec 2026.", or nothing when no date is known. */
export const readOnText = (readOn?: string) => (readOn ? `RBI text read on ${fmtDate(readOn)}.` : '');

/** The words of the line, for tests and for anywhere that can't show a link. */
export function independenceText(readOn?: string): string {
  return ['Independent site, not affiliated with RBI.', readOnText(readOn), "Always check RBI's own page before acting."]
    .filter(Boolean).join(' ');
}

/**
 * Says that this site is not RBI and when RBI's text was last read. Shown on every page, in print too.
 * `readOn` is the latest read over all documents, or one document's own date.
 */
export function IndependenceLine({ readOn, className }: { readOn?: string; className?: string }) {
  return (
    <p className={['independence', className].filter(Boolean).join(' ')}>
      Independent site, not affiliated with RBI. {readOnText(readOn)}{readOn ? ' ' : ''}
      Always check <a href={RBI_HOME} target="_blank" rel="noopener noreferrer">RBI's own page<span className="sr-only"> (opens RBI's website)</span></a> before acting.
    </p>
  );
}
