import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { adminApi, type EntityTypeClicks } from '../../api/admin';
import { Card, EmptyState, ErrorState, Loading, Segmented, TextButton } from '../../components/ui';
import { MEASURES, NOT_PICKED, audience, entityRowsInOrder, periodLabel, type EntityMeasure } from './audience';

const num = (n: number) => n.toLocaleString('en-IN');

/**
 * Clicks by the entity type readers picked on this site, for every period at once. It doesn't follow the page's
 * period or filter. Pressing a type's name filters the page to it.
 */
export function EntityTypeCard({ onPick }: { onPick: (entityType: string) => void }) {
  const q = useQuery({ queryKey: ['activity-entity-types'], queryFn: adminApi.activityByEntityType });
  const [measure, setMeasure] = useState<EntityMeasure>('people');
  return (
    <Card title="By entity type" className="entity-card" padded={false}
          actions={<Segmented label="Count" options={MEASURES} value={measure} onChange={setMeasure} />}>
      {q.isLoading ? <Loading label="Loading entity types" /> : q.error ? <ErrorState error={q.error} />
        : q.data!.rows.length === 0 ? <EmptyState icon="eye" title="No clicks yet.">Counts start when readers open documents.</EmptyState>
        : <EntityTable periods={q.data!.periods} rows={entityRowsInOrder(q.data!.rows)} measure={measure} onPick={onPick} />}
      <div className="card-note">
        <p className="muted small">Clicks from before we started counting by entity type show under Not picked yet.</p>
      </div>
    </Card>
  );
}

function EntityTable({ periods, rows, measure, onPick }:
  { periods: number[]; rows: EntityTypeClicks[]; measure: EntityMeasure; onPick: (entityType: string) => void }) {
  const word = MEASURES.find((m) => m.value === measure)!.label;
  return (
    <div className="dt">
      <div className="dt-scroll">
        <table className="entity-table">
          <caption className="sr-only">{word} by entity type, for each period</caption>
          <thead>
            <tr>
              <th scope="col">Entity type</th>
              {periods.map((p) => <th key={p} scope="col" className="is-right">{periodLabel(p)}</th>)}
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.entityType ?? NOT_PICKED}>
                <th scope="row"><EntityName row={r} onPick={onPick} /></th>
                {r[measure].map((n, i) => <td key={periods[i]} className="is-right">{n === 0 ? <span className="muted">0</span> : num(n)}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function EntityName({ row, onPick }: { row: EntityTypeClicks; onPick: (entityType: string) => void }) {
  const value = row.entityType ?? NOT_PICKED;
  // The name starts with the words on the button, so voice control finds it by what it says.
  const show = audience(value, row.name).showDocuments;
  const label = row.entityType ? show : `${row.name}: ${show.charAt(0).toLowerCase()}${show.slice(1)}`;
  return (
    <>
      <TextButton className={`cell-title ${row.entityType ? '' : 'muted'}`} aria-label={label} onClick={() => onPick(value)}>{row.name}</TextButton>
      {!row.entityType && <span className="cell-sub">Readers who haven't chosen an entity type.</span>}
    </>
  );
}
