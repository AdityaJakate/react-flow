import type { DutyFunction, DutyType } from '../../api/types';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { useWatchlist } from '../../hooks/useWatchlist';
import { FollowButton } from './FollowButton';
import { themeLabel } from './following';

type Theme = 'dutyType' | 'who' | 'term';

/** Shortest search worth following. */
const TERM_MIN = 2;

/**
 * Under the register's toolbar, once a duty type, a Who or a search is set: "Follow:" and a toggle for each one,
 * so what changes for that theme shows on Overview.
 */
export function RegisterFollowRow({ dutyType, who, term }: { dutyType?: DutyType; who?: DutyFunction; term?: string }) {
  const { available } = useWatchlist();
  // Settles once typing stops, so the button doesn't follow each letter.
  const words = useDebouncedValue((term ?? '').trim(), 300);
  const themes: { kind: Theme; value: string }[] = [];
  if (dutyType) themes.push({ kind: 'dutyType', value: dutyType });
  if (who) themes.push({ kind: 'who', value: who });
  if (words.length >= TERM_MIN) themes.push({ kind: 'term', value: words });
  if (!available || themes.length === 0) return null;
  return (
    <p className="small follow-row">
      <span>Follow:</span>
      {themes.map((t) => <FollowButton key={t.kind} kind={t.kind} value={t.value} label={themeLabel(t.kind, t.value)} look="text" />)}
    </p>
  );
}
