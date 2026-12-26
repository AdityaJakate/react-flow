import type { ReactNode } from 'react';
import type { CompareRow } from '../api/types';
import { Badge, type Tone } from './ui';

const TONES: Record<string, Tone> = { Added: 'green', Removed: 'red', Rewritten: 'amber' };
export const compareTone = (kind: string): Tone => TONES[kind] ?? 'neutral';

type Props = {
  oldLabel: string;
  newLabel: string;
  rows: CompareRow[];
  /** Shown in a cell with no stored text, when that side should have some. */
  missing?: (row: CompareRow, side: 'old' | 'new') => ReactNode;
};

/** Whether a side of a row should hold text: an added paragraph has no old text, a removed one no new text. */
export const expectsText = (row: CompareRow, side: 'old' | 'new') => (side === 'old' ? row.kind !== 'Added' : row.kind !== 'Removed');

/** Old and new text side by side, paragraph by paragraph. Stacks into cards on a phone; keeps its columns in print. */
export function CompareTable({ oldLabel, newLabel, rows, missing }: Props) {
  const cell = (r: CompareRow, side: 'old' | 'new') => {
    const text = side === 'old' ? r.oldText : r.newText;
    if (text) return text;
    return missing && expectsText(r, side) ? <span className="muted">{missing(r, side)}</span> : null;
  };
  return (
    <div className="dt-scroll">
      <table className="compare">
        <thead><tr><th style={{ width: '90px' }}>Paragraph</th><th style={{ width: '110px' }}>Change</th><th>{oldLabel}</th><th>{newLabel}</th></tr></thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={`${r.para}-${i}`} className={`kind-${r.kind.toLowerCase()}`}>
              <td>{r.para}</td>
              <td><Badge tone={compareTone(r.kind)}>{r.kind}</Badge></td>
              <td className="old" data-label={oldLabel}>{cell(r, 'old')}</td>
              <td className="new" data-label={newLabel}>{cell(r, 'new')}{r.note && <div className="cell-sub">{r.note}</div>}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
