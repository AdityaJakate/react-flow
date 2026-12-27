import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { fmtDate, lakh } from '../api/format';
import type { PenaltyGroup, PenaltyRow } from '../api/types';
import { SourceTag } from '../components/SourceTag';
import { Card, DataTable, EmptyState, ErrorState, LinkButton, Loading, PageHeader, SidePanel, TextButton, type Column } from '../components/ui';
import {
  ENTITY_PARAM, THEME_PARAM, actSourceLink, entityGroupOf, mappingText, penaltySearchText, powerLine, sampleLine, uncheckedPowerLine,
} from '../features/penalties/penalties';
import { paraUrl } from '../features/reader/reader';
import { usePageTitle } from '../hooks/usePageTitle';
import { useUrlState } from '../hooks/useUrlState';

const OUR_MAPPING = { kind: 'OUR_MAPPING' } as const;

/** Monetary penalties RBI published, filtered by our mapping of entity type and theme, with the checked statutory section. */
export function PenaltiesPage() {
  usePageTitle('Penalties');
  const { get, set } = useUrlState();
  const entityGroup = entityGroupOf(get(ENTITY_PARAM));
  const theme = get(THEME_PARAM);
  const q = useQuery({ queryKey: ['penalties', entityGroup, theme], queryFn: () => api.penalties({ entityGroup, theme }),
    placeholderData: keepPreviousData });
  const [pickCode, setPickCode] = useState<string>();
  const r = q.data;
  const pick = r?.rows.find((p) => p.code === pickCode);
  const group = r?.groups.find((g) => g.code === entityGroup);

  const columns = useMemo<Column<PenaltyRow>[]>(() => [
    { key: 'date', header: 'Order date', width: '130px', render: (p) => <span className="nowrap">{fmtDate(p.orderDate)}</span>, sortValue: (p) => p.orderDate },
    { key: 'who', narrow: 'title', header: 'Entity', width: '220px', sortValue: (p) => p.entityName,
      render: (p) => <TextButton className="cell-title" onClick={() => setPickCode(p.code)}>{p.entityName}</TextButton> },
    { key: 'group', header: 'Entity type', width: '120px', render: (p) => <span className="cell-sub">{p.entityGroupLabel}</span>, sortValue: (p) => p.entityGroupLabel },
    { key: 'amt', header: 'Penalty', width: '120px', align: 'right', render: (p) => <span className="cell-title">{lakh(p.amountLakh)}</span>, sortValue: (p) => p.amountLakh },
    { key: 'found', narrow: 'full', header: 'What RBI found', render: (p) => <span className="cell-sub">{p.finding}</span> },
    { key: 'rule', narrow: 'full', header: 'Our paragraph mapping', width: '200px', render: (p) => <span className="cell-sub">{mappingText(p)}</span> },
  ], []);

  if (q.isLoading) return <Loading />;
  if (!r) return <ErrorState error={q.error} />;
  const filtered = !!entityGroup || !!theme;

  return (
    <>
      <PageHeader title="Penalties" subtitle="Monetary penalties RBI published, with the paragraph each one is about where we could map it." />
      <div className="filters penalty-filters">
        <label className="inline-select">Entity type
          <select value={entityGroup ?? ''} onChange={(e) => set({ [ENTITY_PARAM]: e.target.value || undefined })}>
            <option value="">All entities</option>
            {r.groups.map((g) => <option key={g.code} value={g.code}>{g.label} ({g.count})</option>)}
          </select></label>
        <label className="inline-select">Theme
          <select value={theme ?? ''} onChange={(e) => set({ [THEME_PARAM]: e.target.value || undefined })}>
            <option value="">All themes</option>
            {/* A theme from an old link that no penalty has now still shows as chosen, so the empty table makes sense. */}
            {theme && !r.themes.some((t) => t.key === theme) && <option value={theme}>{theme}</option>}
            {r.themes.map((t) => <option key={t.key} value={t.key}>{t.label} ({t.count})</option>)}
          </select></label>
        <SourceTag tag={OUR_MAPPING} />
        <p className="small muted">{r.mappingNote}</p>
      </div>
      {q.error && <ErrorState error={q.error} />}
      <p className="small count-line" aria-live="polite">{sampleLine(r)}</p>
      {group && <StatutoryCard group={group} />}
      <Card padded={false}>
        <DataTable rows={r.rows} columns={columns} rowKey={(p) => p.code} onRowClick={(p) => setPickCode(p.code)}
                   initialSort={{ key: 'date', dir: 'desc' }} searchText={penaltySearchText} searchPlaceholder="Search penalties"
                   emptyText={filtered
                     ? <EmptyState icon="scale" title="No penalties match these filters">Try All themes.</EmptyState>
                     : 'No penalties loaded yet.'} />
      </Card>
      <PenaltyPanel pick={pick} onClose={() => setPickCode(undefined)} />
    </>
  );
}

/** The section of the Act RBI fines this group under, only where an editor checked it against the Act's text. */
function StatutoryCard({ group }: { group: PenaltyGroup }) {
  const powers = group.powers;
  return (
    <Card title="The section RBI penalises under">
      {powers.length === 0 ? <p>{uncheckedPowerLine(group)}</p> : powers.map((p) => {
        const link = actSourceLink(p.sourceUrl);
        return (
          <div key={`${p.act}-${p.section}`} className="power">
            <p>{powerLine(group, p)}</p>
            <p className="small muted">{p.label}</p>
            <p className="small">
              <a href={p.sourceUrl} target="_blank" rel="noopener noreferrer">{link.text}<span className="sr-only"> ({link.opens})</span></a>
              {' '}<span className="muted">Read on {fmtDate(p.readOn)}</span>
            </p>
          </div>
        );
      })}
    </Card>
  );
}

function PenaltyPanel({ pick, onClose }: { pick?: PenaltyRow; onClose: () => void }) {
  const notes = pick?.textSays ?? [];
  return (
    <SidePanel open={!!pick} title={pick?.entityName ?? ''} onClose={onClose}
               actions={pick && <>
                 {pick.pressUrl && <LinkButton to={pick.pressUrl} icon="external">RBI press release</LinkButton>}
                 {pick.documentCode && <LinkButton to={`/documents/${encodeURIComponent(pick.documentCode)}?tab=penalties`} variant="primary" icon="eye">Open the document</LinkButton>}
               </>}>
      {pick && (
        <dl className="facts">
          <dt>Penalty</dt><dd>{lakh(pick.amountLakh)}</dd>
          <dt>Order date</dt><dd>{fmtDate(pick.orderDate)}{pick.pressDate ? `, published ${fmtDate(pick.pressDate)}` : ''}</dd>
          <dt>Entity type</dt><dd className="fact-line">{pick.entityGroupLabel} <SourceTag tag={OUR_MAPPING} /></dd>
          <dt>What RBI found</dt><dd>{pick.finding}</dd>
          <dt>Our paragraph mapping</dt>
          <dd className="fact-line">
            {pick.documentCode && pick.para
              ? <Link to={paraUrl('', pick.documentCode, pick.para)}>{mappingText(pick)}</Link>
              : <span>{mappingText(pick)}</span>}
            {pick.documentCode && <SourceTag tag={OUR_MAPPING} />}
          </dd>
          {(pick.ruleNote || notes.length > 0) && <>
            <dt>What the text says</dt>
            <dd>
              {pick.ruleNote && <p>{pick.ruleNote} <SourceTag tag={OUR_MAPPING} /></p>}
              {notes.length > 0 && <>
                <ul className="bullets">{notes.map((n) => <li key={n.text}>{n.text} <span className="muted">(para {n.paras.join(', ')})</span></li>)}</ul>
                <p className="small"><SourceTag tag={{ kind: 'AI_UNCHECKED' }} /> The sections the Directions are made under, not the section of this penalty.</p>
              </>}
            </dd>
          </>}
          {pick.steps.length > 0 && <><dt>How to avoid it</dt><dd><ol>{pick.steps.map((s) => <li key={s}>{s}</li>)}</ol></dd></>}
        </dl>
      )}
    </SidePanel>
  );
}
