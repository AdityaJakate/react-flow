import { useMemo } from 'react';
import type { SourceTag } from '../../api/types';
import { isAiUnchecked } from '../../components/SourceTag';
import { EmptyState, TextButton, Toggle } from '../../components/ui';
import { useStoredToggle } from '../../hooks/useStoredToggle';

/** One choice for the whole site: the register and every reader share it. Off on screen; print always leaves these out. */
export const HIDE_UNCHECKED_AI_KEY = 'rbi.hideUncheckedAi';

/** The list with or without the duties AI wrote that no person has checked yet. */
export function useUncheckedAiFilter<T extends { sourceTag?: SourceTag }>(items: T[]) {
  const [hide, setHide] = useStoredToggle(HIDE_UNCHECKED_AI_KEY, false);
  const unchecked = useMemo(() => items.filter(isAiUnchecked).length, [items]);
  const shown = useMemo(() => (hide ? items.filter((o) => !isAiUnchecked(o)) : items), [items, hide]);
  return { hide, setHide, shown, unchecked, hidden: hide ? unchecked : 0 };
}

/** Class for a row or card holding an unchecked AI duty, which the print stylesheet leaves out. */
export const uncheckedAiClass = (item: { sourceTag?: SourceTag }) => (isAiUnchecked(item) ? 'is-ai-unchecked' : undefined);

export function HideUncheckedAiToggle({ hide, setHide }: { hide: boolean; setHide: (on: boolean) => void }) {
  return <Toggle checked={hide} onChange={setHide} label="Hide unchecked AI" />;
}

/** Says how many duties the switch hides, with a way to show them. Screen readers hear the count change. */
export function HiddenAiCount({ hidden, onShow }: { hidden: number; onShow: () => void }) {
  return (
    <p className="small muted hidden-count" aria-live="polite">
      {hidden > 0 && <>
        {hidden === 1 ? '1 hidden because AI wrote it and no one has checked it yet.' : `${hidden} hidden because AI wrote them and no one has checked them yet.`}
        {' '}<TextButton onClick={onShow}>Show them</TextButton>
      </>}
    </p>
  );
}

export function AllHiddenState({ onShow }: { onShow: () => void }) {
  return (
    <EmptyState icon="sparkle" title="Every obligation here is an AI draft, not checked" action={<TextButton onClick={onShow}>Show them</TextButton>}>
      Turn off Hide unchecked AI to see them.
    </EmptyState>
  );
}

/** Shown on paper only, where unchecked AI duties are always left out. */
export function PrintedWithoutAiNote({ unchecked }: { unchecked: number }) {
  return unchecked > 0 ? <p className="print-only small">Printed without obligations that AI wrote and no one has checked.</p> : null;
}
