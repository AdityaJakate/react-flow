import { dueRuleOf } from '../../api/format';
import type { Obligation } from '../../api/types';
import { DueLabel } from '../../components/DueLabel';
import { FUNCTION_LABEL } from '../../components/DutyBadges';
import { PENDING_BEARER, bearerText, conditionOf, dateChips, othersDutyPending } from './dutyCard';

type Props = {
  o: Pick<Obligation, 'bearer' | 'functions' | 'due' | 'dueOn' | 'para' | 'quote' | 'issuedOn' | 'inForceFrom' | 'firstDueOn'> & Partial<Pick<Obligation, 'sourceTag'>>;
  /** The document's issue date, for an older server that sends none on the duty. */
  documentIssuedOn?: string;
  today?: Date;
};

/**
 * The reader's duty card facts: Who (with a note when a change of who must do it waits for a second check), By when, and "Unless or provided that" (RBI's own condition, only when the quote
 * has one), then the three dates as chips.
 */
export function DutyFacts({ o, documentIssuedOn, today }: Props) {
  const names = (o.functions ?? []).map((f) => FUNCTION_LABEL[f]?.full ?? f);
  const condition = conditionOf(o.quote);
  const chips = dateChips(o, documentIssuedOn, today);
  return (
    <>
      <dl className="duty-facts">
        <div><dt>Who</dt><dd>{bearerText(o.bearer)}{names.length > 0 && `: ${names.join(', ')}`}
          {othersDutyPending(o) && <span className="small muted bearer-pending"> {PENDING_BEARER}</span>}</dd></div>
        <div><dt>By when</dt><dd><DueLabel rule={dueRuleOf(o)} today={today} /></dd></div>
        {condition && <div><dt>Unless or provided that</dt><dd>
          <q>{condition}</q> <span className="small muted">(RBI's words)</span></dd></div>}
      </dl>
      {chips.length > 0 && (
        <ul className="date-chips" aria-label="Dates">
          {chips.map((c) => <li key={c.key}>{c.text}</li>)}
        </ul>
      )}
    </>
  );
}
