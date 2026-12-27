import { fmtInstant } from '../api/format';
import type { SourceKind, SourceTag as Tag } from '../api/types';
import { Badge, Icon, type IconName, type Tone } from './ui';

const LOOK: Record<SourceKind, { tone: Tone; icon: IconName; dashed?: boolean; className?: string }> = {
  RBI_TEXT: { tone: 'neutral', icon: 'docs', className: 'badge-outline' },
  AI_UNCHECKED: { tone: 'ai', icon: 'sparkle', dashed: true },
  REVIEWED: { tone: 'ai', icon: 'check' },
  OUR_MAPPING: { tone: 'purple', icon: 'link' },
};

/** A person's name as shown to readers: never a whole email address. */
const displayName = (who: string) => who.split('@')[0];

export function sourceTagText(tag: Tag): string {
  switch (tag.kind) {
    case 'RBI_TEXT': return 'RBI text';
    case 'AI_UNCHECKED': return 'AI, not checked';
    case 'OUR_MAPPING': return 'Our mapping';
    case 'REVIEWED': {
      const who = tag.reviewedBy ? displayName(tag.reviewedBy) : 'an editor';
      const on = fmtInstant(tag.reviewedAt);
      return `Reviewed by ${who}${on ? ` on ${on}` : ''}`;
    }
  }
}

export const isAiUnchecked = (item: { sourceTag?: Tag }) => item.sourceTag?.kind === 'AI_UNCHECKED';

export const AI_UNCHECKED_NOTE = "AI, not checked: read from RBI's text by AI and not yet checked by a person. Check the cited paragraph before you rely on it.";

/** The one line that explains the "AI, not checked" tag, shown once per list. */
export function UncheckedAiNote() {
  return <p className="muted small">{AI_UNCHECKED_NOTE}</p>;
}

/** Where a piece of text came from: RBI's own words, AI not yet checked, checked by a person, or our own mapping. */
export function SourceTag({ tag }: { tag?: Tag }) {
  if (!tag) return null;
  const look = LOOK[tag.kind];
  return (
    <Badge tone={look.tone} dashed={look.dashed} pill className={look.className}>
      <Icon name={look.icon} size={12} />{sourceTagText(tag)}
    </Badge>
  );
}

const SUMMARY_SOURCES: Record<string, { tag: 'AI_UNCHECKED' | 'RBI_TEXT'; line: string }> = {
  ai: { tag: 'AI_UNCHECKED', line: "Written by AI from RBI's text, in plain words, and not yet checked by a person. Check the full text before you rely on it." },
  extract: { tag: 'RBI_TEXT', line: "RBI's own sentences, picked from the text." },
};

/** Who wrote a document's summary, from its `summaryKind`: AI, RBI's own sentences, or (undefined) an editor. */
export const summarySource = (summaryKind?: string) => (summaryKind ? SUMMARY_SOURCES[summaryKind] : undefined);
