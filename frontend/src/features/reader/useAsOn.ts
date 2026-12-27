import { useCallback } from 'react';
import { isoDay } from '../../api/format';
import { useUrlState } from '../../hooks/useUrlState';
import { AS_ON_PARAM, parseAsOn } from './asOn';

/**
 * The date the reader works its document out for, kept in the address (`?asOn=2026-03-31`) so a link, a reload and
 * every tab show the same date. Undefined means today: choosing today, or a date that isn't valid, removes it.
 */
export function useAsOn(today = new Date()) {
  const { get, set } = useUrlState();
  const asOn = parseAsOn(get(AS_ON_PARAM));
  const day = isoDay(today);
  const setAsOn = useCallback((date?: string) => {
    const valid = parseAsOn(date);
    set({ [AS_ON_PARAM]: valid && valid !== day ? valid : undefined });
  }, [set, day]);
  return { asOn: asOn === day ? undefined : asOn, setAsOn };
}
