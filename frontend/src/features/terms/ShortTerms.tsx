import { useCallback, useState } from 'react';
import { Link } from 'react-router-dom';
import { SHORT_TERMS, TERMS_PATH, markTermsSeen, termsSeen } from './terms';

/**
 * Whether to show the short terms here: yes until this browser has seen the current version. The answer is fixed when
 * the part mounts, so the terms don't vanish while the visitor is reading them; `seen` remembers them for next time.
 */
export function useShortTerms() {
  const [show] = useState(() => !termsSeen());
  const seen = useCallback(() => markTermsSeen(), []);
  return { show, seen };
}

/** The short terms, with a link to the full terms page. */
export function ShortTerms({ className }: { className?: string }) {
  return (
    <div className={['short-terms', className].filter(Boolean).join(' ')}>
      <p className="small"><strong>Before you use this</strong></p>
      <ul className="small">{SHORT_TERMS.map((t) => <li key={t}>{t}</li>)}</ul>
      <p className="small"><Link to={TERMS_PATH}>Read the full terms of use</Link></p>
    </div>
  );
}

/** After the short terms have been shown: one line with the link. */
export function TermsLink() {
  return <p className="small muted">Using this means you have read the <Link to={TERMS_PATH}>terms of use</Link>.</p>;
}
