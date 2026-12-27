import { useState } from 'react';
import type { ParserPart } from '../../api/admin';
import { Button, Collapse } from '../../components/ui';

/** One closed card per parser, with its rules and limits, and Open all or Close all above them. */
export function ParserList({ parsers }: { parsers: ParserPart[] }) {
  const [open, setOpen] = useState<ReadonlySet<string>>(new Set());
  const allOpen = parsers.length > 0 && parsers.every((p) => open.has(p.id));
  const toggle = (id: string, on: boolean) => setOpen((s) => { const next = new Set(s); if (on) next.add(id); else next.delete(id); return next; });
  if (parsers.length === 0) return <p className="muted">No parsing rules listed.</p>;
  return (
    <>
      <div>
        <Button size="sm" variant="ghost" onClick={() => setOpen(allOpen ? new Set() : new Set(parsers.map((p) => p.id)))}>
          {allOpen ? 'Close all' : 'Open all'}
        </Button>
      </div>
      {parsers.map((p) => (
        <Collapse key={p.id} level={3} title={p.name} count={p.rules.length} open={open.has(p.id)} onOpenChange={(on) => toggle(p.id, on)}>
          <p className="muted small">Used by {p.usedBy}.</p>
          <h4 className="sub">Rules</h4>
          <ul>{p.rules.map((r) => <li key={r}>{r}</li>)}</ul>
          <h4 className="sub">Limits</h4>
          {p.limits.length === 0 ? <p className="muted">No limits listed.</p> : <ul>{p.limits.map((l) => <li key={l}>{l}</li>)}</ul>}
        </Collapse>
      ))}
    </>
  );
}
