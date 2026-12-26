import { useState } from 'react';
import { Link } from 'react-router-dom';
import type { ParagraphNotice } from '../../api/types';
import { Icon, TextButton } from '../../components/ui';
import { noticeText } from './reader';

/** Notices shown before "N more changes". */
export const NOTICES_SHOWN = 3;

function NoticeLine({ n }: { n: ParagraphNotice }) {
  const t = noticeText(n);
  return (
    <p className={`small para-notice para-notice-${t.when}`}>
      <Icon name={t.when === 'future' ? 'calendar' : 'edit'} size={14} />
      <span>{t.before}<Link to={`/documents/${encodeURIComponent(n.documentCode)}`}>{n.title}</Link>{t.after}</span>
    </p>
  );
}

/** What other documents do to this paragraph, soonest first; the server sorts them. */
export function ParagraphNotices({ notices }: { notices?: ParagraphNotice[] }) {
  const [all, setAll] = useState(false);
  if (!notices?.length) return null;
  const shown = all ? notices : notices.slice(0, NOTICES_SHOWN);
  const more = notices.length - NOTICES_SHOWN;
  return (
    <div className="para-notices">
      {shown.map((n) => <NoticeLine key={`${n.documentCode}-${n.kind}`} n={n} />)}
      {more > 0 && !all && (
        <TextButton className="small" onClick={() => setAll(true)}>{more === 1 ? '1 more change' : `${more} more changes`}</TextButton>
      )}
    </div>
  );
}
