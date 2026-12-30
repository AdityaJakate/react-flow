import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { fmtDate } from '../../api/format';
import type { ParagraphHistory } from '../../api/types';
import { ErrorState, Loading, TextButton } from '../../components/ui';

type Version = ParagraphHistory['versions'][number];

/** "From 1 Jan 2023 to 1 Jun 2026", "From 1 Jun 2026", or "Never in force (replaced the same day)". */
export function versionSpan(v: Pick<Version, 'validFrom' | 'validTo'>): string {
  if (v.validFrom && v.validTo && v.validFrom === v.validTo) return 'Never in force (replaced the same day)';
  const from = v.validFrom ? `From ${fmtDate(v.validFrom)}` : 'From the start';
  return v.validTo ? `${from} to ${fmtDate(v.validTo)}` : `${from}, current`;
}

/** Who wrote a version, in words. */
export const madeByText = (v: Pick<Version, 'madeBy' | 'amendmentCode' | 'amendmentTitle'>) =>
  (v.madeBy === 'amendment' ? `Written by applying ${v.amendmentTitle ?? v.amendmentCode ?? 'an amendment'}`
    : v.madeBy === 'import' ? "Read from RBI's page" : 'Written here');

/**
 * Every version of a paragraph, oldest first, read only when asked for. `address` is the version key the server
 * sends ("c2/5.2"); it is never shown.
 */
export function ParagraphVersions({ code, address, count }: { code: string; address: string; count: number }) {
  const [open, setOpen] = useState(false);
  const id = useId();
  const q = useQuery({ queryKey: ['para-history', code, address], queryFn: () => api.paragraphHistory(code, address), enabled: open, staleTime: 600_000 });
  return (
    <div className="para-versions">
      <TextButton className="small" aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)}>
        {open ? 'Hide earlier versions' : `All ${count} versions of this paragraph`}
      </TextButton>
      {open && (
        <div id={id}>
          {q.isLoading ? <Loading label="Loading versions" /> : q.error ? <ErrorState error={q.error} /> : (
            <ol className="rows compact" aria-label="Versions of this paragraph, oldest first">
              {q.data!.versions.map((v, i) => (
                <li key={`${v.validFrom}-${i}`} className="row">
                  <div className="row-main">
                    <div className="row-meta">
                      <span>{versionSpan(v)}</span>
                      <span>{v.amendmentCode ? <>Written by applying <Link to={`/documents/${encodeURIComponent(v.amendmentCode)}`}>{v.amendmentTitle ?? v.amendmentCode}</Link></> : madeByText(v)}</span>
                    </div>
                    <p className="para-text small">{v.text}</p>
                  </div>
                </li>
              ))}
            </ol>
          )}
        </div>
      )}
    </div>
  );
}
