import { createContext, useCallback, useContext, useState, type ReactNode } from 'react';

type Announce = (message: string) => void;
const LiveRegionContext = createContext<Announce>(() => {});

/**
 * The page's one polite live region. Success messages ("Saved", "Excel file downloaded") go here, so a screen reader
 * hears them without the keyboard moving. Errors don't: they show beside what failed, with role="alert".
 */
export function LiveRegionProvider({ children }: { children: ReactNode }) {
  const [said, setSaid] = useState({ text: '', n: 0 });
  // A new key each time, so the same words said twice are read twice.
  const announce = useCallback<Announce>((text) => setSaid((s) => ({ text, n: s.n + 1 })), []);
  return (
    <LiveRegionContext.Provider value={announce}>
      {children}
      <div className="sr-only" role="status" aria-live="polite" data-testid="live-region">
        {said.text && <p key={said.n}>{said.text}</p>}
      </div>
    </LiveRegionContext.Provider>
  );
}

/** Says a message in the shared live region. Outside a LiveRegionProvider it does nothing. */
export const useAnnounce = () => useContext(LiveRegionContext);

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
