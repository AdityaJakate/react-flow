import { useState } from 'react';
import { Link } from 'react-router-dom';
import { fmtDate, fmtInstant } from '../api/format';
import type { Change, ChangeKind } from '../api/types';
import { Badge, Card, TextButton, type Tone } from './ui';

const KINDS: Partial<Record<ChangeKind, { label: string; tone: Tone; order: number }>> = {
  added: { label: 'Added', tone: 'green', order: 0 },
  changed: { label: 'Changed', tone: 'neutral', order: 1 },
  retired: { label: 'Retired', tone: 'neutral', order: 2 },
};

const FIELD_NAMES: Record<string, string> = {
  title: 'title', plain: 'plain words', quote: "RBI's text", para: 'paragraph', due: 'due rule',
  dutyType: 'duty type', functions: 'who', applicability: 'who it covers',
};

/** What one change did, in plain words: "From 1 Apr 2027", "Changed: title, due rule", "No longer applies from 1 Apr 2027". */
export function changeLine(c: Change): string {
  switch (c.kind) {
    case 'added': return c.effectiveFrom ? `From ${fmtDate(c.effectiveFrom)}` : `Added on ${fmtInstant(c.changedAt)}`;
    case 'changed': {
      const names = Object.keys(c.fields ?? {}).map((k) => FIELD_NAMES[k] ?? k);
      return names.length ? `Changed: ${names.join(', ')}` : 'Changed';
    }
    case 'retired': return c.effectiveFrom ? `No longer applies from ${fmtDate(c.effectiveFrom)}` : 'No longer applies';
    default: return '';
  }
}

/** Changes to the register, added first, then changed, then retired; newest first within each. Reviews are not changes. */
export function registerChanges(changes: Change[]): Change[] {
  return changes.filter((c) => KINDS[c.kind])
    .sort((a, b) => KINDS[a.kind]!.order - KINDS[b.kind]!.order || b.changedAt.localeCompare(a.changedAt));
}

const FIRST = 20;

/**
 * What this document added to, changed in or took out of the obligations register.
 * Added and changed duties link to their card on the Obligations tab; a retired duty has no card there.
 */
export function RegisterChanges({ changes }: { changes: Change[] }) {
  const [all, setAll] = useState(false);
  const rows = registerChanges(changes);
  if (rows.length === 0) return null;
  const shown = all ? rows : rows.slice(0, FIRST);
  return (
    <Card title={<>Register changes <span className="count">{rows.length}</span></>}>
      <ul className="rows compact">
        {shown.map((c) => {
          const kind = KINDS[c.kind]!;
          return (
            <li key={`${c.kind}-${c.obligationCode}-${c.changedAt}`} className="row">
              <div className="row-main">
                <div className="row-meta"><Badge tone={kind.tone}>{kind.label}</Badge><span>{changeLine(c)}</span></div>
                <div className="row-title">
                  {c.kind === 'retired' ? c.obligationTitle
                    : <Link to={{ search: '?tab=obligations', hash: `#ob-${c.obligationCode}` }}>{c.obligationTitle}</Link>}
                </div>
              </div>
            </li>
          );
        })}
      </ul>
      {rows.length > FIRST && (
        <p className="small"><TextButton onClick={() => setAll(!all)}>{all ? 'Show fewer' : `Show all ${rows.length}`}</TextButton></p>
      )}
    </Card>
  );
}
