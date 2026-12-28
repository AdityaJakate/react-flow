import type { ClassifiedBy, DutyFunction, DutyType } from '../api/types';
import { Badge, Icon } from './ui';

/** What kind of duty it is, in the words readers see. One map for every screen. */
export const DUTY_TYPE_LABEL: Record<DutyType, string> = {
  policy: 'Policy', return: 'Return', disclosure: 'Disclosure', board_approval: 'Board approval',
  process: 'Process', prohibition: 'Prohibition', records: 'Records',
};

/** Who a duty names: a short form for chips, and the full name for screen readers and lists. */
export const FUNCTION_LABEL: Record<DutyFunction, { short: string; full: string }> = {
  board: { short: 'Board', full: 'Board' },
  acb: { short: 'ACB', full: 'Audit Committee of the Board' },
  rmc: { short: 'RMC', full: 'Risk Management Committee' },
  alco: { short: 'ALCO', full: 'Asset Liability Committee' },
  itsc_ciso: { short: 'ITSC / CISO', full: 'IT Strategy Committee or CISO' },
  cco: { short: 'CCO', full: 'Chief Compliance Officer' },
  principal_officer: { short: 'Principal Officer', full: 'Principal Officer' },
  nodal_officer: { short: 'Nodal Officer', full: 'Nodal Officer' },
  internal_audit: { short: 'Internal audit', full: 'Internal audit' },
  credit: { short: 'Credit', full: 'Credit' },
  ops: { short: 'Operations', full: 'Operations' },
};

export const DUTY_TYPES = Object.keys(DUTY_TYPE_LABEL) as DutyType[];
export const DUTY_FUNCTIONS = Object.keys(FUNCTION_LABEL) as DutyFunction[];

/** The label, or the raw value from a newer server that sends a type we don't know yet. */
export const dutyTypeLabel = (type: DutyType | string) => DUTY_TYPE_LABEL[type as DutyType] ?? type;

/** "Audit Committee of the Board (ACB)", or just "Board" when the short form is the name. */
export function functionOptionLabel(f: DutyFunction): string {
  const { short, full } = FUNCTION_LABEL[f];
  return short === full ? full : `${full} (${short})`;
}

/** What the duty is. Rectangular and neutral: pills are kept for where a text came from. */
export function DutyTypeBadge({ type }: { type?: DutyType | string }) {
  if (!type) return null;
  return <Badge className="duty-type">{dutyTypeLabel(type)}</Badge>;
}

/** Who the duty names, as short chips; screen readers hear the full names. */
export function FunctionChips({ functions, emptyText }: { functions?: DutyFunction[]; emptyText?: boolean }) {
  if (!functions?.length) {
    return emptyText ? <span className="muted"><span aria-hidden>–</span><span className="sr-only">No function named</span></span> : null;
  }
  return (
    <span className="row-meta function-chips">
      {functions.map((f) => {
        const label = FUNCTION_LABEL[f] ?? { short: f, full: f };
        return (
          <Badge key={f}>
            {label.short === label.full ? label.full : <>
              <abbr title={label.full} aria-hidden>{label.short}</abbr><span className="sr-only">{label.full}</span>
            </>}
          </Badge>
        );
      })}
    </span>
  );
}

/** Our reading that RBI has penalised the theme of this duty. Never RBI's own words, so it looks like "Our mapping". */
export function PenalisedThemeBadge({ show = true }: { show?: boolean }) {
  if (!show) return null;
  return (
    <Badge tone="purple" pill className="penalised-theme">
      <Icon name="link" size={12} /><span className="sr-only">Our mapping: </span>RBI has penalised this theme
    </Badge>
  );
}

const CLASSIFIED_BY_TEXT: Record<ClassifiedBy, string> = {
  rules: 'Sorted by our keyword rules, not checked',
  ai: 'Sorted by AI · not checked',
  editor: 'Set by an editor',
};

export const classifiedByText = (by?: ClassifiedBy) => (by ? CLASSIFIED_BY_TEXT[by] : undefined);

/** Who sorted the duty into its type, as a quiet line: never a badge. */
export function ClassifiedBy({ by }: { by?: ClassifiedBy }) {
  const text = classifiedByText(by);
  return text ? <span className="small muted">{text}</span> : null;
}
