import { Link } from 'react-router-dom';
import type { DocRef, DocumentDependencies, DocumentLinkRef } from '../../api/admin';
import { TypeBadge } from '../../components/DocBits';
import { Card, ErrorState, Loading } from '../../components/ui';
import { DELETE_GROUP_LABELS, deleteGroups, dependencyText, linkGroups, relationText } from './dependencies';
import { useDependencies } from './useDependencies';

/** What the document is tied to: links both ways, what ended it, what it ended, and what a delete would do. */
export function DependenciesCard({ code }: { code: string }) {
  const q = useDependencies(code);
  return (
    <Card title="Dependencies" id="dependencies">
      {q.isLoading ? <Loading label="Checking links" /> : q.error ? <ErrorState error={q.error} /> : <DependenciesBody deps={q.data!} />}
    </Card>
  );
}

function DependenciesBody({ deps }: { deps: DocumentDependencies }) {
  const links = linkGroups(deps.links);
  return (
    <div className="stack">
      <section>
        <h3 className="sub">Links to other documents</h3>
        {links.length === 0 ? <p className="muted">No other document links to this one, and it links to none.</p> : (
          <dl className="facts">
            {links.map((g) => (
              <div key={g.label} className="facts-row">
                <dt>{g.label}</dt>
                <dd><ul className="plain-list">{g.links.map((l) => <LinkRow key={`${l.direction}-${l.relation}-${l.code}`} link={l} showRelation={g.label === 'Other links'} />)}</ul></dd>
              </div>
            ))}
          </dl>
        )}
      </section>
      {(deps.endedBy || deps.ends.length > 0) && (
        <dl className="facts">
          {deps.endedBy && <div className="facts-row"><dt>Ended by</dt><dd><ul className="plain-list"><DocRow doc={deps.endedBy} /></ul></dd></div>}
          {deps.ends.length > 0 && (
            <div className="facts-row"><dt>Ends</dt><dd><ul className="plain-list">{deps.ends.map((d) => <DocRow key={d.code} doc={d} />)}</ul></dd></div>
          )}
        </dl>
      )}
      <IfDeleted deps={deps} />
    </div>
  );
}

function IfDeleted({ deps }: { deps: DocumentDependencies }) {
  const groups = deleteGroups(deps);
  return (
    <section>
      <h3 className="sub">If you delete it</h3>
      {deps.removedWithIt.length === 0 && <p className="muted">Deleting it removes only the document itself.</p>}
      {groups.length > 0 && (
        <dl className="facts">
          {groups.map((g) => (
            <div key={g.key} className="facts-row">
              <dt>{DELETE_GROUP_LABELS.card[g.key]}</dt>
              <dd><ul className="plain-list inline">{g.counts.map((c) => <li key={c.key}>{dependencyText(c)}</li>)}</ul></dd>
            </div>
          ))}
        </dl>
      )}
    </section>
  );
}

function LinkRow({ link, showRelation }: { link: DocumentLinkRef; showRelation: boolean }) {
  return (
    <li className="dep-row">
      <TypeBadge type={link.type} />
      <span>
        <DocLink doc={link} />
        {showRelation && <span className="cell-sub">{relationText(link)}</span>}
      </span>
    </li>
  );
}

function DocRow({ doc }: { doc: DocRef }) {
  return <li className="dep-row"><DocLink doc={doc} /></li>;
}

function DocLink({ doc }: { doc: DocRef }) {
  return <><Link to={`/admin/documents/${encodeURIComponent(doc.code)}`}>{doc.title}</Link> <span className="muted mono small">{doc.code}</span></>;
}
