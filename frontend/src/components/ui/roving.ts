export type Orientation = 'horizontal' | 'both';

/**
 * Where the arrow, Home and End keys move in a group with one tab stop (tabs, radio buttons).
 * Returns undefined for any other key, so the key keeps its usual job.
 */
export function rovingIndex(key: string, index: number, count: number, orientation: Orientation = 'horizontal'): number | undefined {
  if (count <= 0) return undefined;
  const next = orientation === 'both' ? ['ArrowRight', 'ArrowDown'] : ['ArrowRight'];
  const prev = orientation === 'both' ? ['ArrowLeft', 'ArrowUp'] : ['ArrowLeft'];
  if (next.includes(key)) return (index + 1) % count;
  if (prev.includes(key)) return (index - 1 + count) % count;
  if (key === 'Home') return 0;
  if (key === 'End') return count - 1;
  return undefined;
}

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/** The elements inside el that Tab can reach, in order. */
export function focusableIn(el: HTMLElement | null): HTMLElement[] {
  return el ? Array.from(el.querySelectorAll<HTMLElement>(FOCUSABLE)) : [];
}
