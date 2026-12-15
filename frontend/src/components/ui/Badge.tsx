import type { ReactNode } from 'react';

export type Tone = 'neutral' | 'blue' | 'green' | 'amber' | 'red' | 'purple';

export function Badge({ tone = 'neutral', children, title }: { tone?: Tone; children: ReactNode; title?: string }) {
  return <span className={`badge badge-${tone}`} title={title}>{children}</span>;
}

const TYPE_TONES: Record<string, Tone> = {
  'Master Direction': 'blue', Amendment: 'purple', Circular: 'green', Notification: 'green', Draft: 'amber', Withdrawn: 'neutral', Act: 'blue',
};
export const typeTone = (t: string): Tone => TYPE_TONES[t] ?? 'neutral';
export const priorityTone = (p: string): Tone => (p === 'High' ? 'red' : p === 'Medium' ? 'amber' : 'neutral');
