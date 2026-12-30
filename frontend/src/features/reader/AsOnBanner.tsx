import { Link } from 'react-router-dom';
import { daysFromToday, fmtDate } from '../../api/format';
import type { AsOn, DocumentSummary, Link as DocLink } from '../../api/types';
import { StatusBadge } from '../../components/StatusBadge';
import { Card, TextButton } from '../../components/ui';
import { AS_ON_NOTE, FUTURE_LINE, amendmentFromText, asOnTitle, issuedAfterLine, sinceLine, textFromLine } from './asOn';

/** The date a dated reader shows, how it was worked out, and the way back to today. Prints with the page. */
export function AsOnBanner({ asOn, doc, onToday, today = new Date() }:
  { asOn: AsOn; doc: Pick<DocumentSummary, 'issuedOn'>; onToday: () => void; today?: Date }) {
  const before = issuedAfterLine(doc, asOn.date);
  const since = sinceLine(asOn);
  const textFrom = textFromLine(asOn);
  return (
    <div className="banner as-on-banner" role="region" aria-label="Date shown">
      <p><strong>{asOnTitle(asOn.date)}</strong></p>
      <p>{asOn.note || AS_ON_NOTE}</p>
      {daysFromToday(asOn.date, today) > 0 && <p>{FUTURE_LINE}</p>}
      {before && <p>{before}</p>}
      {textFrom && <p>{textFrom}</p>}
      {asOn.textAsOn && <p>RBI's text below is as it stood on {fmtDate(asOn.date)}.{since ? ` ${since}` : ''}</p>}
      <TextButton onClick={onToday}>Back to today</TextButton>
    </div>
  );
}

function AmendmentList({ title, links }: { title: string; links: DocLink[] }) {
  return (
    <>
      <h3 className="sub">{title} ({links.length})</h3>
      {links.length === 0 ? <p className="muted">None</p> : (
        <ul className="rows compact">
          {links.map((l) => (
            <li key={l.code} className="row">
              <div className="row-main">
                <div className="row-title"><Link to={`/documents/${encodeURIComponent(l.code)}`}>{l.title}</Link></div>
                <div className="row-meta"><span>{amendmentFromText(l)}</span><StatusBadge status={l.status} statusKind={l.statusKind} /></div>
              </div>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

/** The documents that change this one, split by whether they were in force on the date. */
export function AsOnAmendments({ asOn }: { asOn: AsOn }) {
  const on = fmtDate(asOn.date);
  return (
    <Card title="Amendments" className="as-on-amendments">
      <AmendmentList title={`In force on ${on}`} links={asOn.amendmentsInForce} />
      <AmendmentList title={`Not yet in force on ${on}`} links={asOn.amendmentsNotYet} />
    </Card>
  );
}
