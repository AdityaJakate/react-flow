import { useCallback, useRef, type MouseEvent } from 'react';
import type { GateState, Obligation } from '../../api/types';
import { GateLine } from '../../components/GateLine';
import { Button } from '../../components/ui';
import { useDisclosure } from '../../hooks/useDisclosure';
import { useDismiss } from '../../hooks/useDismiss';
import { useProfile } from '../profile/profile';
import { useScope } from '../scope/scope';
import { ShortTerms, TermsLink, useShortTerms } from '../terms/ShortTerms';
import { EXPORT_GATING_LINE, EXPORTS, exportFilename, exportPath, exportRowCount, type ExportKind } from './export';
import { useFileDownload } from './useFileDownload';

type Props = {
  /** The register for the page's scope, before the page's own filters: what the file holds. */
  obligations: Pick<Obligation, 'sourceTag'>[];
  gate?: GateState;
  /** The page's own filters are narrowing the list: the file doesn't follow them, so say so. */
  filtered?: boolean;
};

const KINDS: ExportKind[] = ['csv', 'ics'];

/** The Obligations page's Export button: a small popover (not an ARIA menu) with the two files and what goes in them. */
export function ExportMenu({ obligations, gate, filtered }: Props) {
  const { profile } = useProfile();
  const { scope, mine } = useScope();
  const menu = useDisclosure();
  const wrap = useRef<HTMLDivElement>(null);
  const file = useFileDownload();
  const busy = file.busy as ExportKind | undefined;
  const terms = useShortTerms();
  const error = file.error;

  const settings = { profile, scope };
  const rows = exportRowCount(obligations);
  const { close } = menu;
  const dismiss = useCallback((how: 'escape' | 'outside') => close(how === 'escape'), [close]);
  useDismiss(wrap, menu.open, dismiss);

  const download = async (kind: ExportKind) => {
    terms.seen();
    const saved = await file.start({ key: kind, path: exportPath(kind, settings), filename: (n) => n ?? exportFilename(kind), done: EXPORTS[kind].done });
    if (saved) close();
  };

  return (
    <div className="popover-wrap" ref={wrap}>
      <Button icon="download" {...menu.triggerProps}>Export</Button>
      {menu.open && (
        <div id={menu.panelId} className="popover export-menu" role="group" aria-label="Export">
          {terms.show && <ShortTerms />}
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
          <p className="small muted">{EXPORT_GATING_LINE}</p>
          {!terms.show && <TermsLink />}
          {rows === 0 && <p className="small muted" role="status">Nothing to export with these settings.</p>}
          {error && <p className="field-error" role="alert">{error}</p>}
        </div>
      )}
    </div>
  );
}
