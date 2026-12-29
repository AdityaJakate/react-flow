import type { LockedField } from '../../api/admin';
import type { Bearer, DutyFunction, DutyType } from '../../api/types';
import { DUTY_FUNCTIONS, DUTY_TYPES, dutyTypeLabel, functionOptionLabel } from '../../components/DutyBadges';
import { CheckChips, SelectField, TextAreaField, TextField } from '../../components/ui';
import { BEARERS, bearerText } from '../dutyCard/dutyCard';
import type { Draft } from './verdicts';

type Props = {
  draft: Draft;
  onChange: (d: Draft) => void;
  locked?: LockedField[];
  /** Fields can't be changed now (a second check is pending, or the duty is retired). */
  readOnly?: boolean;
  /** The server sends who must do it (C3); older ones don't, so the field isn't offered. */
  withBearer: boolean;
};

const LOCKED_HELP = 'Locked: an editor changed it, so AI re-reads leave it alone.';

/** The AI line as fields an editor can change before Save edit: Must do, By when, Plain line, citation, duty type, who, bearer. */
export function AiLineFields({ draft, onChange, locked = [], readOnly, withBearer }: Props) {
  const set = <K extends keyof Draft>(k: K, v: Draft[K]) => onChange({ ...draft, [k]: v });
  const help = (f: LockedField) => (locked.includes(f) ? LOCKED_HELP : undefined);
  return (
    <fieldset className="ai-line" disabled={readOnly}>
      <legend className="sr-only">The AI line, to edit</legend>
      <div className="ai-line-grid">
        <TextField label="Must do" value={draft.title} help={help('title')} onChange={(e) => set('title', e.target.value)} />
        <TextField label="By when" value={draft.dueText} help={help('due') ?? 'As RBI words it; the due rules read it again.'}
                   onChange={(e) => set('dueText', e.target.value)} />
      </div>
      <TextAreaField label="Plain line" rows={2} value={draft.plain} help={help('plain')} onChange={(e) => set('plain', e.target.value)} />
      <div className="ai-line-grid">
        <TextField label="Citation (paragraph)" value={draft.para} help={help('para') ?? "As RBI's stored text labels it, such as IV/2 or 5.1."}
                   onChange={(e) => set('para', e.target.value)} />
        <TextField label="Clause" value={draft.address} help={help('address') ?? 'With its clause, as RBI prints it: IV/2(1)(b), 5.1 proviso or 7 Explanation 1.'} onChange={(e) => set('address', e.target.value)} />
        <SelectField label="Duty type" value={draft.dutyType} help={help('dutyType')} onChange={(e) => set('dutyType', e.target.value as DutyType)}>
          {DUTY_TYPES.map((t) => <option key={t} value={t}>{dutyTypeLabel(t)}</option>)}
        </SelectField>
        {withBearer && (
          <SelectField label="Who must do it" value={draft.bearer} help={help('bearer')} onChange={(e) => set('bearer', e.target.value as Bearer)}>
            {BEARERS.map((b) => <option key={b} value={b}>{bearerText(b)}</option>)}
          </SelectField>
        )}
      </div>
      <CheckChips legend="Who does it" options={DUTY_FUNCTIONS.map((f) => ({ value: f, label: functionOptionLabel(f) }))}
                  value={draft.functions} onChange={(v) => set('functions', v as DutyFunction[])} />
    </fieldset>
  );
}
