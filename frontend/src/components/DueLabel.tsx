import { dueText, isDueSoon, referenceText } from '../api/format';
import type { DueRule } from '../api/types';
import { Badge } from './ui';

/**
 * When a duty is due. A fixed date in the next 30 days is marked amber; an undated duty is marked
 * with a dashed border and says which paragraph to check. Everything else is plain text.
 */
export function DueLabel({ rule, today = new Date() }: { rule: DueRule; today?: Date }) {
  const text = dueText(rule, today);
  const reference = referenceText(rule);
  const undated = rule.kind === 'undated' || (rule.kind === 'fixed' && !rule.dueOn);
  const main = isDueSoon(rule, today)
    ? <Badge tone="amber">{text}<span className="sr-only"> (due soon)</span></Badge>
    : undated ? <Badge dashed>{text}</Badge> : <span>{text}</span>;
  return (
    <span className="due">
      {main}
      {reference && <span className="small muted">{reference}</span>}
    </span>
  );
}
