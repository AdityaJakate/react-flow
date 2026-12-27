import { useState } from 'react';
import { Link } from 'react-router-dom';
import type { ParagraphNotice } from '../../api/types';
import { Icon, TextButton } from '../../components/ui';
import { dayAsDate, noticeOnDateText } from './asOn';
import { noticeText } from './reader';

/** Notices shown before "N more changes". */
export const NOTICES_SHOWN = 3;

/** `onDate`: the date a dated reader shows; the notice is worded for that day and says whether it was in force then. */
function NoticeLine({ n, onDate }: { n: ParagraphNotice; onDate?: string }) {
  const t = noticeText(n, onDate ? dayAsDate(onDate) : undefined);
  const after = onDate ? `${t.after.replace(/\.$/, '')}${noticeOnDateText(n)}.` : t.after;
  return (
    <p className={`small para-notice para-notice-${t.when}`}>
      <Icon name={t.when === 'future' ? 'calendar' : 'edit'} size={14} />
      <span>{t.before}<Link to={`/documents/${encodeURIComponent(n.documentCode)}`}>{n.title}</Link>{after}</span>
    </p>
  );
}

/** What other documents do to this paragraph, soonest first; the server sorts them. */
export function ParagraphNotices({ notices, onDate }: { notices?: ParagraphNotice[]; onDate?: string }) {
  const [all, setAll] = useState(false);
  if (!notices?.length) return null;
  const shown = all ? notices : notices.slice(0, NOTICES_SHOWN);
  const more = notices.length - NOTICES_SHOWN;
  return (
    <div className="para-notices">
      {shown.map((n) => <NoticeLine key={`${n.documentCode}-${n.kind}`} n={n} onDate={onDate} />)}
      {more > 0 && !all && (
        <TextButton className="small" onClick={() => setAll(true)}>{more === 1 ? '1 more change' : `${more} more changes`}</TextButton>
      )}
    </div>
  );
}
