import type { Coverage, EntityType } from '../api/types';
import { Badge } from './ui';

/** What the type card says about how much is written up. A server without `coverage` is read from `loaded`. */
export const coverageOf = (t: Pick<EntityType, 'coverage' | 'loaded'>): Coverage | undefined => t.coverage ?? (t.loaded ? undefined : 'none');

export const COVERAGE_TEXT: Record<Coverage, string> = {
  edited: 'Edited data pack plus AI write-ups',
  ai_only: 'AI write-ups only, not yet reviewed',
  none: 'Not loaded yet',
};

/** The second line of an entity type card. */
export function CoverageLine({ type }: { type: Pick<EntityType, 'coverage' | 'loaded'> }) {
  const coverage = coverageOf(type);
  if (!coverage) return null;
  const text = COVERAGE_TEXT[coverage];
  if (coverage === 'edited') return <span className="type-coverage small">{text}</span>;
  if (coverage === 'ai_only') return <Badge tone="ai" dashed>{text}</Badge>;
  return <Badge>{text}</Badge>;
}
