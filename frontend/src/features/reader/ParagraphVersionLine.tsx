import { Link } from 'react-router-dom';
import type { Paragraph } from '../../api/types';
import { Icon } from '../../components/ui';
import { amendedFromText, changedByText, changedOnText, deletedOnText } from './asOn';

const docLink = (code: string) => `/documents/${encodeURIComponent(code)}`;

/** The amendment, linked to its own page when we hold it; a later reading of RBI's page, in words. */
function By({ c }: { c: { by?: string; amendmentCode?: string; amendmentTitle?: string } }) {
  const text = changedByText(c);
  return c.amendmentCode ? <Link to={docLink(c.amendmentCode)}>{text}</Link> : <>{text}</>;
}

/** A paragraph deleted after the date shown (as-on view only). */
export const isDeletedLater = (p: Paragraph, onDate?: string) =>
  !!onDate && (!!p.deletedOn || p.changedSince?.kind === 'deleted');

/**
 * What happened to a paragraph's text after the date the reader shows: "Changed on 1 Jun 2026 by <amendment>" or
 * "Deleted on 1 Jun 2026 by <amendment>". On today's view, a paragraph an amendment wrote says so. Nothing on an
 * older server.
 */
export function ParagraphVersionLine({ p, onDate }: { p: Paragraph; onDate?: string }) {
  if (onDate) {
    const c = p.changedSince;
    if (isDeletedLater(p, onDate)) {
      const on = p.deletedOn ?? c?.on;
      return (
        <p className="small para-version para-version-deleted">
          <Icon name="x" size={14} />
          <span>{on ? deletedOnText(on) : 'Deleted later'}{c && (c.amendmentCode || c.by) ? <> by <By c={c} /></> : null}.
            {' '}<span className="muted">Shown struck, as it stood on that date.</span></span>
        </p>
      );
    }
    if (c && c.kind === 'changed') {
      return (
        <p className="small para-version para-version-changed">
          <Icon name="edit" size={14} />
          <span>{changedOnText(c)} <By c={c} />. <span className="muted">The text below is as it stood on the date shown.</span></span>
        </p>
      );
    }
    return null;
  }
  const v = p.version;
  const from = amendedFromText(v);
  if (from === undefined || !v) return null;
  return (
    <p className="small muted para-version">
      <Icon name="edit" size={14} />
      <span>As amended by <By c={{ by: 'amendment', amendmentCode: v.amendmentCode, amendmentTitle: v.amendmentTitle }} />{from ? ` ${from}` : ''}.</span>
    </p>
  );
}
