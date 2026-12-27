import type { Obligation } from '../../api/types';
import { Icon, TextButton } from '../../components/ui';
import { useDisclosure } from '../../hooks/useDisclosure';
import { ReportForm } from './ReportForm';

/** A text button that opens "Report an error" beneath it, for a duty's card in the reader. */
export function ReportErrorToggle({ obligation }: { obligation: Pick<Obligation, 'code' | 'title'> }) {
  const report = useDisclosure();
  return (
    <div className="report-toggle">
      <TextButton {...report.triggerProps}><Icon name="flag" size={14} /> Report an error</TextButton>
      {report.open && <ReportForm id={report.panelId} obligation={obligation} onCancel={() => report.close()} />}
    </div>
  );
}
