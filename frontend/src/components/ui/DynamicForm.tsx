import type { AttributeSchema, FieldOption, SchemaField } from '../../api/types';

export type FormValues = Record<string, string | string[]>;

const opt = (o: FieldOption) => (typeof o === 'string' ? { value: o, label: o } : o);

export function defaults(schema: AttributeSchema, current: FormValues = {}): FormValues {
  const out: FormValues = {};
  for (const f of schema.fields) {
    if (current[f.key] !== undefined) out[f.key] = current[f.key];
    else if (f.type === 'multi') out[f.key] = [];
    else if (f.default !== undefined) out[f.key] = f.default;
    else out[f.key] = '';
  }
  return out;
}

export function missingRequired(schema: AttributeSchema, values: FormValues): SchemaField[] {
  return schema.fields.filter((f) => f.required && (!values[f.key] || (Array.isArray(values[f.key]) && values[f.key].length === 0)));
}

/**
 * Renders a form from a JSON field schema (select, yes/no, multi-select, text).
 * The same schema format can describe entity profiles, assessments or any other form a compliance module needs.
 */
export function DynamicForm({ schema, values, onChange }: { schema: AttributeSchema; values: FormValues; onChange: (v: FormValues) => void }) {
  const set = (k: string, v: string | string[]) => onChange({ ...values, [k]: v });
  return (
    <div className="form-grid">
      {schema.fields.map((f) => {
        const id = `f-${f.key}`;
        const val = values[f.key];
        return (
          <div key={f.key} className={`field ${f.type === 'multi' ? 'field-wide' : ''}`}>
            <label htmlFor={f.type === 'multi' || f.type === 'yesno' ? undefined : id} className="field-label">
              {f.label}{f.required && <span className="req" aria-label="required"> *</span>}
            </label>
            {f.type === 'select' && (
              <select id={id} value={(val as string) ?? ''} onChange={(e) => set(f.key, e.target.value)}>
                <option value="">Choose…</option>
                {(f.options ?? []).map(opt).map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            )}
            {f.type === 'text' && <input id={id} value={(val as string) ?? ''} onChange={(e) => set(f.key, e.target.value)} />}
            {f.type === 'yesno' && (
              <div className="segmented" role="radiogroup" aria-label={f.label}>
                {['yes', 'no'].map((v) => (
                  <button key={v} type="button" role="radio" aria-checked={val === v} className={val === v ? 'is-active' : ''}
                          onClick={() => set(f.key, v)}>{v === 'yes' ? 'Yes' : 'No'}</button>
                ))}
              </div>
            )}
            {f.type === 'multi' && (
              <div className="checks" role="group" aria-label={f.label}>
                {(f.options ?? []).map(opt).map((o) => {
                  const list = Array.isArray(val) ? val : [];
                  const on = list.includes(o.value);
                  return (
                    <label key={o.value} className={`check ${on ? 'is-on' : ''}`}>
                      <input type="checkbox" checked={on}
                             onChange={() => set(f.key, on ? list.filter((x) => x !== o.value) : [...list, o.value])} />
                      <span>{o.label}</span>
                    </label>
                  );
                })}
              </div>
            )}
            {f.help && <p className="field-help">{f.help}</p>}
          </div>
        );
      })}
    </div>
  );
}
