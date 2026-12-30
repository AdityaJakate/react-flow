import { whereCited } from '../api/format';
import type { CarveOut } from '../api/types';

/** Who the sentence names, joined: "Base Layer NBFCs, HFCs", or the fallback words. */
const named = (c: CarveOut, none: string) => (c.entityTypes?.length ? c.entityTypes.join(', ') : none);

/** Whether RBI's sentence leaves out the types it names ("shall not apply to …") rather than keeping only them. */
export const isExclusion = (c?: CarveOut | null) => c?.kind === 'excludes';

/**
 * "Who it covers may be narrower: see para 5.1 proviso", while no editor has confirmed RBI's narrowing sentence. The
 * server's own `line` when it sends one.
 */
export function carveOutLine(c?: CarveOut | null): string | undefined {
  if (!c || c.confirmed) return undefined;
  return c.line?.trim() || `Who it covers may be narrower: see ${whereCited(c.address) ?? "RBI's text"}`;
}

/**
 * Once an editor confirmed it: "Covers only Upper Layer NBFCs, as para 5.1 says", or for an exclusion "Doesn't cover
 * Base Layer NBFCs, as para 5 says". The server's own `line` when it sends one.
 */
export function carveOutConfirmedLine(c?: CarveOut | null): string | undefined {
  if (!c?.confirmed) return undefined;
  if (c.line?.trim()) return c.line.trim();
  const where = whereCited(c.address);
  return `${isExclusion(c) ? "Doesn't cover" : 'Covers only'} ${named(c, 'the entities RBI names')}${where ? `, as ${where} says` : ''}`;
}

/** What confirming means, for the editor's button: "it covers only Upper Layer NBFCs" or "it doesn't cover HFCs". */
export const carveOutEffect = (c: CarveOut) =>
  (isExclusion(c) ? `it doesn't cover ${named(c, 'those RBI names')}` : `it covers only ${named(c, 'those RBI names')}`);

/** The notice on a duty: a narrowing RBI's text may make, or the one an editor confirmed. Nothing on an older server. */
export function CarveOutNotice({ carveOut }: { carveOut?: CarveOut | null }) {
  const waiting = carveOutLine(carveOut);
  const confirmed = carveOutConfirmedLine(carveOut);
  if (waiting) return <p className="small carve-out-notice" role="note">{waiting}</p>;
  if (confirmed) return <p className="small muted carve-out-notice">{confirmed}</p>;
  return null;
}
