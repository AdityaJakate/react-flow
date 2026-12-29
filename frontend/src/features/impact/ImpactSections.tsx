import { useState } from 'react';
import { Link } from 'react-router-dom';
import { dueRuleOf, fmtDate, whereCitedTitle } from '../../api/format';
import { SuccessorLine } from '../successors/SuccessorLine';
import type { ImpactNote, ImpactObligation, ImpactSignal } from '../../api/types';
import { MATCH_LOOK, MatchReasons } from '../../components/AppliesBadge';
import { CompareTable } from '../../components/CompareTable';
import { DueLabel } from '../../components/DueLabel';
import { changeLine } from '../../components/RegisterChanges';
import { SourceTag, summarySource } from '../../components/SourceTag';
import { StatusBadge } from '../../components/StatusBadge';
import { Badge, Card, LinkButton, StatCard, TextButton } from '../../components/ui';
import { APPLIES_CHOICES, aiCheckedLine, answersText, countLabel, missingTextLine, paragraphsText, referenceLine, withAttribution } from './impact';

type Props = { note: ImpactNote };

const docPath = (code: string) => `/documents/${encodeURIComponent(code)}`;
const obligationPath = (o: { code: string; documentCode: string }) => ({ pathname: docPath(o.documentCode), search: '?tab=obligations', hash: `#ob-${o.code}` });

/** What the document is, who issued it, what it amends and when it takes effect. */
export function InstrumentSection({ note }: Props) {
  const doc = note.document;
  return (
    <Card title="The instrument">
      <dl className="facts">
        <dt>Document</dt><dd><Link to={docPath(doc.code)}>{doc.title}</Link></dd>
        <dt>RBI reference and date</dt><dd>{referenceLine(doc)}</dd>
        <dt>Department</dt><dd>{note.department ?? 'Department not stated'}</dd>
        <dt>Status</dt><dd><StatusBadge status={doc.status} statusKind={doc.statusKind} /></dd>
        <dt>Amends</dt><dd><Amends note={note} /></dd>
        <dt>Takes effect</dt><dd><EffectiveDates note={note} /></dd>
        {doc.sourceUrl && <><dt>RBI's page</dt><dd><a href={doc.sourceUrl} target="_blank" rel="noopener noreferrer">Open on RBI's website</a></dd></>}
      </dl>
    </Card>
  );
}

function Amends({ note }: Props) {
  if (note.amends.length === 0) return <span className="muted">Nothing recorded as changed or repealed by it.</span>;
  return (
    <ul className="plain-list">
      {note.amends.map((a) => {
        const paras = paragraphsText(a.paragraphs);
        return (
          <li key={a.relation + a.document.code}>
            <span className="muted">{a.relation}</span> <Link to={docPath(a.document.code)}>{a.document.title}</Link>
            {paras && `: ${paras}`} <StatusBadge status={a.status} statusKind={a.statusKind} />
          </li>
        );
      })}
    </ul>
  );
}

function EffectiveDates({ note }: Props) {
  const e = note.effectiveDates;
  const lines = [
    e.effectiveOn && `In force from ${fmtDate(e.effectiveOn)}`,
    e.endedOn && `Ends on ${fmtDate(e.endedOn)}`,
    ...e.paragraphs.map((p) => `Paragraph ${p.para} from ${fmtDate(p.from)}`),
    ...e.takesEffect.map((t) => (t.on ? `${fmtDate(t.on)}: ${t.title}` : t.title)),
  ].filter((l): l is string => !!l);
  if (lines.length === 0 && !e.effective) return <span className="muted">No date stated here. Check RBI's page.</span>;
  return (
    <>
      {e.effective && <p className="tight">RBI's wording: “{e.effective}” <SourceTag tag={{ kind: 'RBI_TEXT' }} /></p>}
      {lines.length > 0 && <ul className="plain-list">{lines.map((l) => <li key={l}>{l}</li>)}</ul>}
    </>
  );
}

/** The document's summary and what it changes, each marked with who wrote it. */
export function SummarySection({ note }: Props) {
  if (note.summary.length === 0 && !note.whatChanged) return null;
  const source = summarySource(note.summaryKind);
  return (
    <Card title={<>In short {source && <SourceTag tag={{ kind: source.tag }} />}</>}>
      {note.summary.length > 0 && <ul className="bullets">{note.summary.map((s) => <li key={s}>{s}</li>)}</ul>}
      {note.whatChanged && (
        <><h3 className="sub quote-head">What it changes <SourceTag tag={{ kind: 'AI_UNCHECKED' }} /></h3><p>{note.whatChanged}</p></>
      )}
    </Card>
  );
}

/** Yes, Partly or "Not matched by your answers: check", always with the answers behind it. */
export function AppliesSection({ note }: Props) {
  return (
    <Card title="Does it apply to you?">
      {!note.applies ? (
        <p>Choose your entity type to see this. <LinkButton to="/setup" size="sm" className="no-print">Your entity</LinkButton></p>
      ) : (
        <>
          <ul className="segmented segmented-display" aria-label="Does it apply to you">
            {APPLIES_CHOICES.map((c) => (
              <li key={c.value} className={c.value === note.applies ? 'is-active' : ''} aria-current={c.value === note.applies ? 'true' : undefined}>
                {c.label}
              </li>
            ))}
          </ul>
          {note.answersUsed.length > 0 && <p>{answersText(note.answersUsed)}</p>}
          <MatchReasons reasons={note.matchReasons} />
        </>
      )}
    </Card>
  );
}

/** The paragraphs before and after, as stored here, with who wrote the rows. */
export function TextChangesSection({ note }: Props) {
  const { comparisons, reason } = note.textChanges;
  const after = note.effectiveDates.effectiveOn ? `From ${fmtDate(note.effectiveDates.effectiveOn)}` : 'After';
  return (
    <Card title="What changes" padded={comparisons.length === 0}>
      {comparisons.length === 0 && <p className="muted">{reason ?? 'No earlier text stored to compare.'}</p>}
      {comparisons.map((c) => (
        <div key={c.document.code} className="impact-compare">
          <p className="quote-head impact-compare-head">
            <Link to={docPath(c.document.code)}>{c.document.title}</Link>
            {c.line && <span className="muted">{c.line}</span>}
            <SourceTag tag={c.sourceTag} />
          </p>
          <CompareTable oldLabel={c.oldLabel ?? 'Before'} newLabel={c.newLabel ?? after}
                        rows={c.rows.map(withAttribution)} missing={missingTextLine} />
        </div>
      ))}
    </Card>
  );
}

const GROUPS = [
  { key: 'added', label: 'Added', tone: 'green' },
  { key: 'changed', label: 'Changed', tone: 'neutral' },
  { key: 'retired', label: 'Retired', tone: 'neutral' },
] as const;

/** Duties this document added to, changed in or took out of the register. */
export function ObligationsSection({ note }: Props) {
  const all = GROUPS.flatMap((g) => note.obligations[g.key]);
  const aiLine = aiCheckedLine(all);
  return (
    <Card title="Obligations">
      <div className="stats impact-stats">
        {GROUPS.map((g) => <StatCard key={g.key} label={g.label} value={note.obligations[g.key].length} />)}
      </div>
      {aiLine && <p className="quote-head small"><SourceTag tag={{ kind: 'AI_UNCHECKED' }} />{aiLine}</p>}
      {all.length === 0 && <p className="muted">No change to the register is recorded for this document.</p>}
      {GROUPS.map((g) => (
        <ObligationGroup key={g.key} kind={g.key} label={g.label} tone={g.tone} items={note.obligations[g.key]} />
      ))}
    </Card>
  );
}

const FIRST = 15;

function ObligationGroup({ kind, label, tone, items }: { kind: 'added' | 'changed' | 'retired'; label: string; tone: 'green' | 'neutral'; items: ImpactObligation[] }) {
  const [all, setAll] = useState(false);
  if (items.length === 0) return null;
  const shown = all ? items : items.slice(0, FIRST);
  return (
    <section className="impact-group" aria-label={countLabel(items.length, label.toLowerCase())}>
      <h3 className="sub">{label} <span className="count">{items.length}</span></h3>
      <ul className="rows compact">
        {shown.map((i) => {
          const o = i.obligation;
          const line = changeLine({ obligationCode: o.code, obligationTitle: o.title, kind, effectiveFrom: i.effectiveFrom, changedAt: i.changedAt, fields: i.fields });
          return (
            <li key={o.code} className="row">
              <div className="row-main">
                <div className="row-title">{kind === 'retired' ? o.title : <Link to={obligationPath(o)}>{o.title}</Link>}</div>
                <div className="row-meta">
                  <Badge tone={tone}>{label}</Badge>
                  <SourceTag tag={o.sourceTag} />
                  {kind !== 'retired' && <DueLabel rule={dueRuleOf(o)} />}
                  {whereCitedTitle(o.address, o.para) && <span>{whereCitedTitle(o.address, o.para)}</span>}
                  {line && <span>{line}</span>}
                  {i.appliesToYou === false && <Badge dashed>{MATCH_LOOK.not_matched.label}</Badge>}
                </div>
                {kind === 'retired' && <SuccessorLine successor={o.successor} />}
              </div>
            </li>
          );
        })}
      </ul>
      {items.length > FIRST && (
        <>
          <p className="small no-print"><TextButton onClick={() => setAll(!all)}>{all ? 'Show fewer' : `Show all ${items.length}`}</TextButton></p>
          {!all && <p className="print-only small muted">{FIRST} of {items.length} shown. The full list is on the document's Obligations tab.</p>}
        </>
      )}
    </section>
  );
}

/** Board approval and reporting to RBI, as we read them from the duties. */
export function SignalsSection({ note }: Props) {
  const documentOf = obligationDocuments(note);
  return (
    <Card title="Board and RBI">
      <Signal label="Board approval needed" signal={note.boardApproval} documentOf={documentOf} />
      <Signal label="Reporting to RBI" signal={note.reportingToRbi} documentOf={documentOf} />
    </Card>
  );
}

/**
 * Which document holds each duty behind a signal. A duty this note's document changed may sit on the Direction it
 * amends, so look it up in the register changes before falling back to this document.
 */
export function obligationDocuments(note: ImpactNote): (code: string) => string {
  const byCode = new Map(GROUPS.flatMap((g) => note.obligations[g.key]).map((i) => [i.obligation.code, i.obligation.documentCode]));
  return (code) => byCode.get(code) ?? note.document.code;
}

function Signal({ label, signal, documentOf }: { label: string; signal: ImpactSignal; documentOf: (code: string) => string }) {
  return (
    <div className="impact-signal">
      <p className="quote-head"><strong>{label}:</strong> {signal.found ? 'Yes' : 'None found in the text'} <SourceTag tag={signal.tag} /></p>
      {signal.basis.length > 0 && (
        <ul className="plain-list">
          {signal.basis.map((b) => (
            <li key={b.code}>
              <Link to={obligationPath({ code: b.code, documentCode: documentOf(b.code) })}>{b.title}</Link>{b.para && <span className="muted">, para {b.para}</span>} <span className="muted">(“{b.matched}”)</span> <SourceTag tag={b.sourceTag} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
