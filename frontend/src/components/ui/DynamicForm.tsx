import type { AttributeSchema, SchemaField } from '../../api/types';
import { CheckChips, toOption } from './CheckChips';

export type FormValues = Record<string, string | string[]>;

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
 * Renders a form from a JSON field schema (select, yes/no, multi-select as check chips, text).
 * The same schema format can describe entity profiles, assessments or any other form a compliance module needs.
 */
export function DynamicForm({ schema, values, onChange }: { schema: AttributeSchema; values: FormValues; onChange: (v: FormValues) => void }) {
  const set = (k: string, v: string | string[]) => onChange({ ...values, [k]: v });
  return (
    <div className="form-grid">
      {schema.fields.map((f) => {
        const val = values[f.key];
        if (f.type === 'multi') return (
          <div key={f.key} className="field field-wide">
            <CheckChips legend={f.label} help={f.help} required={f.required} options={f.options ?? []}
                        value={Array.isArray(val) ? val : []} onChange={(v) => set(f.key, v)} />
          </div>
        );
        const id = `f-${f.key}`;
        return (
          <div key={f.key} className="field">
            <label htmlFor={f.type === 'yesno' ? undefined : id} className="field-label">
              {f.label}{f.required && <span className="req" aria-label="required"> *</span>}
            </label>
            {f.type === 'select' && (
              <select id={id} value={(val as string) ?? ''} onChange={(e) => set(f.key, e.target.value)}>
                <option value="">Choose…</option>
                {(f.options ?? []).map(toOption).map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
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
            {f.help && <p className="field-help">{f.help}</p>}
          </div>
        );
      })}
    </div>
  );
}
