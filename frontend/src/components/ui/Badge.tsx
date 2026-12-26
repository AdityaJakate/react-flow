import type { ReactNode } from 'react';

/** 'ai' (teal) means AI wrote it, and is used for nothing else. */
export type Tone = 'neutral' | 'blue' | 'green' | 'amber' | 'red' | 'purple' | 'ai';

export type BadgeProps = {
  tone?: Tone;
  children: ReactNode;
  title?: string;
  /** A dashed border: no person has checked it. Always say so in the text too. */
  dashed?: boolean;
  /** Round ends, used for where a text came from (as against what a document is). */
  pill?: boolean;
  className?: string;
};

export function Badge({ tone = 'neutral', children, title, dashed, pill, className }: BadgeProps) {
  const cls = ['badge', `badge-${tone}`, dashed && 'badge-dashed', pill && 'badge-pill', className].filter(Boolean).join(' ');
  return <span className={cls} title={title}>{children}</span>;
}

const TYPE_TONES: Record<string, Tone> = {
  'Master Direction': 'blue', Amendment: 'purple', Circular: 'green', Notification: 'green', Draft: 'amber', Withdrawn: 'neutral', Act: 'blue',
};
export const typeTone = (t: string): Tone => TYPE_TONES[t] ?? 'neutral';
export const priorityTone = (p: string): Tone => (p === 'High' ? 'red' : p === 'Medium' ? 'amber' : 'neutral');
