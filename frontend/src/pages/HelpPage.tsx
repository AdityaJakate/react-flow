import { Fragment } from 'react';
import { Link } from 'react-router-dom';
import { Card, PageHeader } from '../components/ui';
import { ReviewCoverageCard } from '../features/review/ReviewCoverage';
import { usePageTitle } from '../hooks/usePageTitle';

const TYPES: [string, string][] = [
  ['Act', 'A law passed by Parliament, such as the RBI Act, 1934. RBI draws its powers from it.'],
  ['Master Direction', 'RBI\'s consolidated rulebook on one subject. It replaces many older circulars and is updated in place.'],
  ['Amendment', 'Changes paragraphs of a Master Direction, usually from a set date.'],
  ['Circular', 'A one-off instruction, such as a sanctions list update or the withdrawal of old circulars.'],
  ['Draft', 'Proposed rules published for comments. It doesn\'t bind anyone until RBI issues the final version.'],
  ['Withdrawn', 'Text that no longer applies. Past breaches of it can still be penalised.'],
];

export function HelpPage() {
  usePageTitle('Help');
  return (
    <>
      <PageHeader title="Help" subtitle="How to read RBI Simplify." />
      <div className="split">
        <Card title="Getting started">
          <ol>
            <li>Open <strong>Your entity</strong> and pick your entity type, then answer the few questions shown.</li>
            <li>The <strong>Overview</strong> shows what is new since your last visit, what falls due in the next 90 days, when rules take effect, and what changed in the period you choose.</li>
            <li>Use <strong>Documents</strong> to see every document. Open one from its title. The switch at the top, <strong>Applies to me</strong> or <strong>All</strong>, picks what applies to you or everything.</li>
            <li>In a document, the tabs show the full text, a summary, obligations, penalties, linked documents and what changed between versions.</li>
            <li>Every document's reader has a button to open it on RBI's website.</li>
          </ol>
        </Card>
        <Card title="Document types">
          <dl className="facts">{TYPES.map(([t, d]) => <Fragment key={t}><dt>{t}</dt><dd>{d}</dd></Fragment>)}</dl>
        </Card>
      </div>
      <Card title="How we decide what applies to you">
        <p>Each document carries a rule based on your answers, such as your entity type, layer and activities. When the rule matches, the document shows as <strong>Applies to you</strong>, with the answers it matched. <strong>Partly applies</strong> means some of its chapters or duties have rules of their own that your answers don't match.</p>
        <p>When the rule doesn't match, the document shows as <strong>Not matched by your answers: check</strong>. An answer, or the rule, may be wrong, so check RBI's page if you are unsure. Your answers stay in this browser and are used only to work out what applies to you.</p>
        <p>We count how many times each document is opened. The count doesn't include who opened it.</p>
      </Card>
      <div className="split">
        <ReviewCoverageCard />
        <Card title="Following">
          <p>Use <strong>Follow</strong> on a document, or on a duty type, a Who or a search in the register. What changes for them since your last visit shows on the Overview.</p>
          <p>The list is kept in this browser only. Nothing is sent to us, and it won't carry to another browser or device.</p>
          <p><Link to="/following">See what you follow</Link></p>
        </Card>
        <Card title="Old circulars">
          <p>RBI has withdrawn many old circulars and moved their rules into Master Directions. Look one up by its number or the words of its title to see where its rules are now.</p>
          <p><Link to="/crosswalk">Where did this circular go?</Link></p>
        </Card>
      </div>
    </>
  );
}
