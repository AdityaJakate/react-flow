import { Link } from 'react-router-dom';
import { fmtDate } from '../../api/format';
import type { Link as DocLink } from '../../api/types';
import { TypeBadge } from '../../components/DocBits';
import { StatusBadge } from '../../components/StatusBadge';
import { Badge, Card, EmptyState } from '../../components/ui';
import { linkGroups } from './reader';

/** Documents this one changes, documents that change it, and other links. The title is the one link in each row. */
export function LinkedDocuments({ links }: { links: DocLink[] }) {
  if (links.length === 0) return <EmptyState icon="link" title="No linked documents" />;
  return (
    <Card title="Linked documents">
      {linkGroups(links).map((g) => (
        <section key={g.kind} className="link-group">
          <h3 className="sub">{g.title}</h3>
          <ul className="rows compact">
            {g.links.map((l) => (
              <li key={l.relation + l.code} className="row">
                <div className="row-main">
                  <div className="row-meta">
                    <Badge>{l.relation}</Badge><TypeBadge type={l.type} />
                    {l.statusKind && <StatusBadge status={l.status} statusKind={l.statusKind} />}
                    <span>Issued {fmtDate(l.issuedOn)}</span>
                  </div>
                  <div className="row-title"><Link to={`/documents/${encodeURIComponent(l.code)}`}>{l.title}</Link></div>
                </div>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </Card>
  );
}
