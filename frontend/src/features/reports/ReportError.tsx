import type { Obligation } from '../../api/types';
import { Button } from '../../components/ui';
import { useDisclosure } from '../../hooks/useDisclosure';
import { ReportForm } from './ReportForm';

export const LOOKS_WRONG = 'Looks wrong';

/** One tap, "Looks wrong", opens the typed report form beneath it, for a duty's card in the reader. */
export function ReportErrorToggle({ obligation }: { obligation: Pick<Obligation, 'code' | 'title'> }) {
  const report = useDisclosure();
  return (
    <div className="report-toggle">
      <Button size="sm" variant="danger" icon="flag" {...report.triggerProps}>{LOOKS_WRONG}</Button>
      {report.open && <ReportForm id={report.panelId} obligation={obligation} onCancel={() => report.close()} />}
    </div>
  );
}
