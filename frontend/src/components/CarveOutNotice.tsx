import { whereCited } from '../api/format';
import type { CarveOut } from '../api/types';

/** "Who it covers may be narrower: see para 5.1 proviso", while no editor has confirmed RBI's narrowing sentence. */
export function carveOutLine(c?: CarveOut | null): string | undefined {
  if (!c || c.confirmed) return undefined;
  return `Who it covers may be narrower: see ${whereCited(c.address) ?? "RBI's text"}`;
}

/** "Covers only Upper Layer NBFCs, as para 5.1 proviso says", once an editor confirmed it. */
export function carveOutConfirmedLine(c?: CarveOut | null): string | undefined {
  if (!c?.confirmed) return undefined;
  const who = c.entityTypes?.length ? c.entityTypes.join(', ') : 'the entities RBI names';
  const where = whereCited(c.address);
  return `Covers only ${who}${where ? `, as ${where} says` : ''}`;
}

/** The notice on a duty: a narrowing RBI's text may make, or the one an editor confirmed. Nothing on an older server. */
export function CarveOutNotice({ carveOut }: { carveOut?: CarveOut | null }) {
  const waiting = carveOutLine(carveOut);
  const confirmed = carveOutConfirmedLine(carveOut);
  if (waiting) return <p className="small carve-out-notice" role="note">{waiting}</p>;
  if (confirmed) return <p className="small muted carve-out-notice">{confirmed}</p>;
  return null;
}
