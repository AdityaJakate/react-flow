import { forwardRef, useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from 'react';

type FieldBits = {
  label: ReactNode;
  /** Under the label, read out with the field. */
  help?: ReactNode;
  /** Shown under the field and tied to it, which also marks the field invalid. */
  error?: string;
  /** Text after the field, such as a character count. Tied to the field too. */
  after?: ReactNode;
  className?: string;
};

/** The ids a field's help, error and after-text get, and the aria-describedby that names them. */
function useDescribedBy(help: ReactNode, error: string | undefined, after: ReactNode) {
  const base = useId();
  const ids = { input: `${base}-input`, help: `${base}-help`, error: `${base}-error`, after: `${base}-after` };
  const describedBy = [help && ids.help, error && ids.error, after && ids.after].filter(Boolean).join(' ') || undefined;
  return { ids, describedBy };
}

/** Only the label names the field; help, error and after-text describe it. */
function FieldShell({ label, help, error, after, className, ids, children }: FieldBits & { ids: Record<'input' | 'help' | 'error' | 'after', string>; children: ReactNode }) {
  return (
    <div className={['field', className].filter(Boolean).join(' ')}>
      <label className="field-label" htmlFor={ids.input}>{label}</label>
      {help && <span id={ids.help} className="field-help">{help}</span>}
      {children}
      {error && <span id={ids.error} className="field-error">{error}</span>}
      {after && <span id={ids.after} className="field-help">{after}</span>}
    </div>
  );
}

/** A labelled text input whose help and error are read out with it. */
export const TextField = forwardRef<HTMLInputElement, FieldBits & Omit<InputHTMLAttributes<HTMLInputElement>, 'className'>>(
  function TextField({ label, help, error, after, className, ...input }, ref) {
    const { ids, describedBy } = useDescribedBy(help, error, after);
    return (
      <FieldShell label={label} help={help} error={error} after={after} className={className} ids={ids}>
        <input ref={ref} id={ids.input} {...input} aria-invalid={error ? true : undefined} aria-describedby={describedBy} />
      </FieldShell>
    );
  });

/** A labelled text area whose help and error are read out with it. */
export const TextAreaField = forwardRef<HTMLTextAreaElement, FieldBits & Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'className'>>(
  function TextAreaField({ label, help, error, after, className, ...area }, ref) {
    const { ids, describedBy } = useDescribedBy(help, error, after);
    return (
      <FieldShell label={label} help={help} error={error} after={after} className={className} ids={ids}>
        <textarea ref={ref} id={ids.input} {...area} aria-invalid={error ? true : undefined} aria-describedby={describedBy} />
      </FieldShell>
    );
  });

/** A labelled select whose help and error are read out with it. The options are its children. */
export const SelectField = forwardRef<HTMLSelectElement, FieldBits & Omit<SelectHTMLAttributes<HTMLSelectElement>, 'className'>>(
  function SelectField({ label, help, error, after, className, children, ...select }, ref) {
    const { ids, describedBy } = useDescribedBy(help, error, after);
    return (
      <FieldShell label={label} help={help} error={error} after={after} className={className} ids={ids}>
        <select ref={ref} id={ids.input} {...select} aria-invalid={error ? true : undefined} aria-describedby={describedBy}>{children}</select>
      </FieldShell>
    );
  });
