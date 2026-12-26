/** One thing to say aloud. A new id says it again, even when the text is the same as last time. */
export interface Announcement { id: number; text: string }

/**
 * A polite live region that stays in the page. Each announcement replaces its child,
 * so screen readers read a repeated message too.
 */
export function LiveRegion({ announcement }: { announcement?: Announcement }) {
  return (
    <p className="sr-only" aria-live="polite">
      {announcement && <span key={announcement.id}>{announcement.text}</span>}
    </p>
  );
}
