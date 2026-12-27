import { useCallback, useId, useRef, useState, type MouseEvent } from 'react';
import { api } from '../../api/client';
import type { GateState, Obligation } from '../../api/types';
import { GateLine } from '../../components/GateLine';
import { Button, useAnnounce } from '../../components/ui';
import { useDisclosure } from '../../hooks/useDisclosure';
import { useDismiss } from '../../hooks/useDismiss';
import { useProfile } from '../profile/profile';
import { useScope } from '../scope/scope';
import { EXPORTS, exportErrorText, exportFilename, exportPath, exportRowCount, saveFile, type ExportKind } from './export';

type Props = {
  /** The register for the page's scope, before the page's own filters: what the file holds. */
  obligations: Pick<Obligation, 'sourceTag'>[];
  /** The site-wide Hide unchecked AI switch. While it is on, unchecked AI duties stay out of the file too. */
  hideUncheckedAi: boolean;
  gate?: GateState;
  /** The page's own filters are narrowing the list: the file doesn't follow them, so say so. */
  filtered?: boolean;
};

const KINDS: ExportKind[] = ['csv', 'ics'];

/** The Obligations page's Export button: a small popover (not an ARIA menu) with the two files and what goes in them. */
export function ExportMenu({ obligations, hideUncheckedAi, gate, filtered }: Props) {
  const { profile } = useProfile();
  const { scope, mine } = useScope();
  const menu = useDisclosure();
  const wrap = useRef<HTMLDivElement>(null);
  const announce = useAnnounce();
  const helpId = useId();
  const [ticked, setTicked] = useState(false);
  const [busy, setBusy] = useState<ExportKind>();
  const [error, setError] = useState<string>();

  const includeUncheckedAi = ticked && !hideUncheckedAi;
  const settings = { profile, scope, includeUncheckedAi };
  const rows = exportRowCount(obligations, includeUncheckedAi);
  const { close } = menu;
  const dismiss = useCallback((how: 'escape' | 'outside') => close(how === 'escape'), [close]);
  useDismiss(wrap, menu.open, dismiss);

  const download = async (kind: ExportKind) => {
    setBusy(kind);
    setError(undefined);
    try {
      const file = await api.download(exportPath(kind, settings));
      saveFile(file.blob, file.filename ?? exportFilename(kind));
      close();
      announce(EXPORTS[kind].done);
    } catch (e) {
      setError(exportErrorText(e));
    } finally {
      setBusy(undefined);
    }
  };

  return (
    <div className="popover-wrap" ref={wrap}>
      <Button icon="download" {...menu.triggerProps}>Export</Button>
      {menu.open && (
        <div id={menu.panelId} className="popover export-menu" role="group" aria-label="Export">
          {gate ? <GateLine gate={gate} onlyUnmet />
            : <p className="small muted">The file ends with a line that says whether this register has finished its checks.</p>}
          {KINDS.map((kind) => {
            const off = rows === 0 || (!!busy && busy !== kind);
            // A real link to the file, so "Save link as" and a middle click work; a plain click fetches it here instead,
            // so the menu can say Preparing and explain a refusal.
            const onClick = (e: MouseEvent<HTMLAnchorElement>) => {
              if (off || busy) { e.preventDefault(); return; }
              if (e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
              e.preventDefault();
              download(kind);
            };
            return (
              <a key={kind} className="menu-option" href={exportPath(kind, settings)} download={exportFilename(kind)}
                 aria-disabled={off || undefined} aria-busy={busy === kind || undefined} onClick={onClick}>
                <span className="menu-option-label">{busy === kind ? 'Preparing…' : EXPORTS[kind].label}</span>
                <span className="menu-option-sub">{EXPORTS[kind].sub}</span>
              </a>
            );
          })}
          <p className="small muted">Uses this page's setting: {mine ? 'Applies to me' : 'All'}.</p>
          {filtered && <p className="small muted">The file holds every duty for this setting, not only the ones these filters show.</p>}
          <div className="check-line">
            <label>
              <input type="checkbox" checked={includeUncheckedAi} disabled={hideUncheckedAi} aria-describedby={helpId}
                     onChange={(e) => setTicked(e.target.checked)} />
              Include duties AI wrote that no one has checked
            </label>
            <p id={helpId} className="field-help">
              {hideUncheckedAi ? 'Hide unchecked AI is on, so they stay out.' : 'Left out unless you tick this.'}
            </p>
          </div>
          {rows === 0 && <p className="small muted" role="status">Nothing to export with these settings.</p>}
          {error && <p className="field-error" role="alert">{error}</p>}
        </div>
      )}
    </div>
  );
}
