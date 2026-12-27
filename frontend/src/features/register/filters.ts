import { useCallback, useMemo } from 'react';
import { dueDateOf, dueRuleOf, dueWindowOf, isUndated, type DueWindow } from '../../api/format';
import type { DutyFunction, DutyType, Obligation } from '../../api/types';
import { DUTY_FUNCTIONS, DUTY_TYPES } from '../../components/DutyBadges';
import { useUrlState } from '../../hooks/useUrlState';

export type DueFilter = DueWindow | 'undated';
export const DUE_FILTERS: { value: DueFilter | 'all'; label: string }[] = [
  { value: 'all', label: 'All' }, { value: '30', label: 'Next 30 days' }, { value: '31-90', label: '31 to 90 days' }, { value: 'undated', label: 'Undated' },
];

export type RegisterFilters = { due?: DueFilter; type?: DutyType; who?: DutyFunction; penalised: boolean };

/** The address keys, as in `/obligations?due=30&type=return&who=cco&penalised=1`. */
export const FILTER_KEYS = ['due', 'type', 'who', 'penalised'] as const;

const oneOf = <T extends string>(values: readonly T[], v?: string): T | undefined => (values.includes(v as T) ? (v as T) : undefined);

/** The filters an address asks for; unknown values are ignored rather than showing an empty list. */
export function readFilters(get: (key: string) => string | undefined): RegisterFilters {
  return {
    due: oneOf<DueFilter>(['30', '31-90', 'undated'], get('due')),
    type: oneOf(DUTY_TYPES, get('type')),
    who: oneOf(DUTY_FUNCTIONS, get('who')),
    penalised: get('penalised') === '1',
  };
}

export const hasFilters = (f: RegisterFilters) => !!(f.due || f.type || f.who || f.penalised);

/** Which due filter a duty falls in: undated, or the window its exact next date falls in, or none. */
export function dueBucket(o: Pick<Obligation, 'due' | 'dueOn' | 'para'>, today = new Date()): DueFilter | undefined {
  const rule = dueRuleOf(o);
  if (isUndated(rule)) return 'undated';
  return dueWindowOf(dueDateOf(rule, today), today);
}

export function matchesFilters(o: Obligation, f: RegisterFilters, bucket: DueFilter | undefined): boolean {
  return (!f.due || bucket === f.due)
    && (!f.type || o.dutyType === f.type)
    && (!f.who || !!o.functions?.includes(f.who))
    && (!f.penalised || !!o.penalisedTheme);
}

/**
 * The register's filters, kept in the address with the scope. Each duty's due window is worked out once per list,
 * not on every change of filter: the register has about 19,000 rows.
 */
export function useRegisterFilters(rows: Obligation[], today = new Date()) {
  const { get, set } = useUrlState();
  const filters = readFilters(get);
  // Worked out again only when the list or the day changes.
  const day = today.toDateString();
  const buckets = useMemo(() => rows.map((o) => dueBucket(o, today)), [rows, day]);
  const { due, type, who, penalised } = filters;
  const shown = useMemo(() => {
    const f = { due, type, who, penalised };
    return hasFilters(f) ? rows.filter((o, i) => matchesFilters(o, f, buckets[i])) : rows;
  }, [rows, buckets, due, type, who, penalised]);
  const setFilter = useCallback((key: (typeof FILTER_KEYS)[number], value?: string) => set({ [key]: value }), [set]);
  const clear = useCallback(() => set(Object.fromEntries(FILTER_KEYS.map((k) => [k, undefined]))), [set]);
  return { filters, active: hasFilters(filters), shown, setFilter, clear };
}

/** "12 of 340 obligations", or "340 obligations" when nothing is filtered out. */
export function countLine(shown: number, total: number): string {
  const noun = total === 1 ? 'obligation' : 'obligations';
  return shown === total ? `${total.toLocaleString('en-IN')} ${noun}` : `${shown.toLocaleString('en-IN')} of ${total.toLocaleString('en-IN')} ${noun}`;
}
