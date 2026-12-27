import { returnsCalendarPath } from '../../api/client';
import type { Profile } from '../../api/types';
import { Button } from '../../components/ui';
import { useFileDownload } from '../export/useFileDownload';
import { returnsCalendarFilename } from './returns';

/** Downloads the returns that have an editor-checked due date on a set day, as a calendar file. Off when none has. */
export function ReturnsCalendarButton({ ready, profile }: { ready: number; profile?: Profile }) {
  const file = useFileDownload();
  const busy = !!file.busy;
  return (
    <div className="calendar-button">
      <Button icon="download" disabled={ready === 0 || busy} aria-busy={busy || undefined}
              onClick={() => file.start({ key: 'returns', path: returnsCalendarPath(profile), filename: () => returnsCalendarFilename(), done: 'Calendar downloaded' })}>
        {busy ? 'Preparing…' : 'Calendar (.ics)'}
      </Button>
      {file.error && <p className="field-error" role="alert">{file.error}</p>}
    </div>
  );
}
