import { Link } from 'react-router-dom';
import type { ReturnDue } from '../../api/types';
import { DueLabel } from '../../components/DueLabel';
import { paraUrl } from '../reader/reader';
import { UNCHECKED_DUE, checkedLine, returnDueRule } from './returns';

/** When a return is due: the editor-checked rule with the paragraph it comes from, or a pointer to the paragraph. */
export function ReturnDueCell({ due }: { due?: ReturnDue }) {
  if (!due) return <span className="muted">{UNCHECKED_DUE}</span>;
  return (
    <div>
      <DueLabel rule={returnDueRule(due)} words={due.words} />
      <div className="small muted"><Link to={paraUrl('', due.documentCode, due.para)} title={due.documentTitle}>
        {checkedLine(due)}<span className="sr-only"> of {due.documentTitle}</span></Link></div>
    </div>
  );
}
