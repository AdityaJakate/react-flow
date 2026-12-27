import { useEffect, useState, type ChangeEvent } from 'react';
import { isoDay } from '../../api/format';
import { TextField } from '../../components/ui';
import { AS_ON_ERROR, AS_ON_MAX, AS_ON_MIN, parseAsOn, type QuickDate } from './asOn';

type Props = {
  /** The chosen date; undefined is today. */
  value?: string;
  onChange: (date?: string) => void;
  quick: QuickDate[];
  today?: Date;
};

/**
 * "Text as on": a date field and quick picks. A whole, valid date takes effect as it is typed; a part-typed or
 * impossible one is dropped when the field is left, with a field error.
 */
export function AsOnControl({ value, onChange, quick, today = new Date() }: Props) {
  const shown = value ?? isoDay(today);
  const [draft, setDraft] = useState(shown);
  const [error, setError] = useState<string>();
  useEffect(() => { setDraft(shown); }, [shown]);

  const change = (e: ChangeEvent<HTMLInputElement>) => {
    const next = e.target.value;
    setDraft(next);
    const valid = parseAsOn(next);
    if (valid) { setError(undefined); onChange(valid); }
  };
  const leave = (e: ChangeEvent<HTMLInputElement>) => {
    if (parseAsOn(draft)) return;
    // An emptied field (not a part-typed one) goes back to today.
    if (!draft && !e.target.validity?.badInput) { setError(undefined); onChange(undefined); return; }
    setError(AS_ON_ERROR);
    setDraft(shown);
  };
  const pick = (q: QuickDate) => { setError(undefined); onChange(q.value); };

  return (
    <div className="as-on">
      <TextField label="Text as on" type="date" value={draft} min={AS_ON_MIN} max={AS_ON_MAX} error={error}
                 onChange={change} onBlur={leave} className="as-on-field" />
      <div className="chips as-on-quick" role="group" aria-label="Quick dates">
        {quick.map((q) => (
          <button key={q.label} type="button" className="chip" aria-pressed={q.value === value} onClick={() => pick(q)}>{q.label}</button>
        ))}
      </div>
    </div>
  );
}
