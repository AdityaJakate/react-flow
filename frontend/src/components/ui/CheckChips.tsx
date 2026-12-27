import { useId } from 'react';
import type { FieldOption } from '../../api/types';

export type ChipOption = { value: string; label: string };

/** A schema option, which may be a bare string, as a value and label. */
export const toOption = (o: FieldOption): ChipOption => (typeof o === 'string' ? { value: o, label: o } : o);

/** Adds the value when it isn't picked, takes it out when it is. Keeps the order the values were picked in. */
export function togglePicked(picked: string[], value: string): string[] {
  return picked.includes(value) ? picked.filter((v) => v !== value) : [...picked, value];
}

type Props = {
  legend: string;
  options: FieldOption[];
  value: string[];
  onChange: (value: string[]) => void;
  help?: string;
  required?: boolean;
  /** Said after the legend, in a lighter weight. */
  hint?: string;
};

/**
 * A group of check boxes drawn as chips, in a fieldset with its legend and help line,
 * so a screen reader announces the question with each choice.
 */
export function CheckChips({ legend, options, value, onChange, help, required, hint = 'pick all that apply' }: Props) {
  const helpId = useId();
  return (
    <fieldset className="check-group" aria-describedby={help ? helpId : undefined}>
      <legend className="field-label">{legend}{hint && <span className="legend-hint"> ({hint})</span>}{required && <span className="req" aria-label="required"> *</span>}</legend>
      {help && <p id={helpId} className="field-help">{help}</p>}
      <div className="checks">
        {options.map(toOption).map((o) => {
          const on = value.includes(o.value);
          return (
            <label key={o.value} className={`check ${on ? 'is-on' : ''}`}>
              <input type="checkbox" checked={on} onChange={() => onChange(togglePicked(value, o.value))} />
              <span>{o.label}</span>
            </label>
          );
        })}
      </div>
    </fieldset>
  );
}
