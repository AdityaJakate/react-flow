import { fmtInstant } from '../api/format';
import type { SourceKind, SourceTag as Tag } from '../api/types';
import { Badge, Icon, type IconName, type Tone } from './ui';

const LOOK: Record<SourceKind, { tone: Tone; icon: IconName; dashed?: boolean; className?: string }> = {
  RBI_TEXT: { tone: 'neutral', icon: 'docs', className: 'badge-outline' },
  AI_UNCHECKED: { tone: 'ai', icon: 'sparkle', dashed: true },
  // Not teal: teal means AI wrote it and nothing more. The words say no person read it.
  AUTO_CHECKED: { tone: 'green', icon: 'checkCircle' },
  REVIEWED: { tone: 'ai', icon: 'check' },
  OUR_MAPPING: { tone: 'purple', icon: 'link' },
  // An editor's change waits for a second editor: amber, with a dashed border, like other things no second person read.
  SECOND_CHECK_PENDING: { tone: 'amber', icon: 'edit', dashed: true },
};

export const AI_DRAFT_TEXT = 'AI draft · not checked';
export const AUTO_CHECKED_TEXT = 'Passed automatic checks · not read by a person';
export const SECOND_CHECK_TEXT = 'Edited, second check pending';
/** A plain accept (or an added duty) of a high-risk line that waits for a second editor: nothing was edited. */
export const CHECKED_ONCE_TEXT = 'Checked once, second check pending';

/** "para 5.2(b)" from "Para 5.2(b)" or "5.2(b)"; a chapter address ("Ch IV, 2(1)(b)") as it is. */
export function addressText(address?: string): string | undefined {
  const a = address?.trim();
  if (!a) return undefined;
  if (/^para\s/i.test(a)) return `para ${a.replace(/^para\s+/i, '')}`;
  if (/^(ch|chapter|annex)\b/i.test(a)) return a;
  return `para ${a}`;
}

export function sourceTagText(tag: Tag): string {
  switch (tag.kind) {
    case 'RBI_TEXT': return 'RBI text';
    case 'AI_UNCHECKED': return AI_DRAFT_TEXT;
    case 'AUTO_CHECKED': return AUTO_CHECKED_TEXT;
    case 'OUR_MAPPING': return 'Our mapping';
    case 'SECOND_CHECK_PENDING': return !tag.secondCheckReason || /edit/.test(tag.secondCheckReason) ? SECOND_CHECK_TEXT : CHECKED_ONCE_TEXT;
    // "Checked by an editor · 12 Dec 2026 · para 5.2(b)", leaving out what isn't known. Never a name or "Verified".
    case 'REVIEWED': return ['Checked by an editor', fmtInstant(tag.reviewedAt), addressText(tag.address)].filter(Boolean).join(' · ');
    // A kind this app doesn't know yet: say no more than an AI draft, as the look does.
    default: return AI_DRAFT_TEXT;
  }
}

export const isAiUnchecked = (item: { sourceTag?: Tag }) => item.sourceTag?.kind === 'AI_UNCHECKED';

export const AI_UNCHECKED_NOTE = `${AI_DRAFT_TEXT}: read from RBI's text by AI; no person has checked it yet.`;

/** The one line that explains the "AI draft · not checked" tag, shown once per list. */
export function UncheckedAiNote() {
  return <p className="muted small">{AI_UNCHECKED_NOTE}</p>;
}

/**
 * Where a piece of text came from: RBI's own words, an AI draft, an AI draft that passed the automatic checks, checked
 * by an editor, edited and waiting for a second editor, or our own mapping.
 */
export function SourceTag({ tag }: { tag?: Tag }) {
  if (!tag) return null;
  const look = LOOK[tag.kind] ?? LOOK.AI_UNCHECKED;
  return (
    <Badge tone={look.tone} dashed={look.dashed} pill className={look.className}>
      <Icon name={look.icon} size={12} />{sourceTagText(tag)}
    </Badge>
  );
}

const SUMMARY_SOURCES: Record<string, { tag: 'AI_UNCHECKED' | 'RBI_TEXT'; line: string }> = {
  ai: { tag: 'AI_UNCHECKED', line: "Written by AI from RBI's text, in plain words. No person has checked it yet." },
  extract: { tag: 'RBI_TEXT', line: "RBI's own sentences, picked from the text." },
};

/** Who wrote a document's summary, from its `summaryKind`: AI, RBI's own sentences, or (undefined) an editor. */
export const summarySource = (summaryKind?: string) => (summaryKind ? SUMMARY_SOURCES[summaryKind] : undefined);

/** The line under every duty: RBI's text wins over ours. */
export const DUTY_FOOT_TEXT = "RBI's text prevails. Reading aid, not legal advice.";

export function DutyFootLine() {
  return <p className="small muted duty-foot">{DUTY_FOOT_TEXT}</p>;
}
