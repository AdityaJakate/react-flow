import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import type { AttributeSchema } from '../../../api/types';
import { DynamicForm, defaults, missingRequired, type FormValues } from '../DynamicForm';

const schema: AttributeSchema = {
  fields: [
    { key: 'layer', label: 'Layer', type: 'select', options: ['Base Layer', 'Middle Layer'], required: true },
    { key: 'deposits', label: 'Takes deposits', type: 'yesno', default: 'no' },
    { key: 'acts', label: 'Activities', type: 'multi', options: [{ value: 'sec', label: 'Securitisation' }] },
  ],
};

function Harness({ onValues }: { onValues: (v: FormValues) => void }) {
  const [v, setV] = useState(defaults(schema));
  return <DynamicForm schema={schema} values={v} onChange={(n) => { setV(n); onValues(n); }} />;
}

describe('DynamicForm', () => {
  it('fills defaults and reports missing required fields', () => {
    const v = defaults(schema);
    expect(v).toEqual({ layer: '', deposits: 'no', acts: [] });
    expect(missingRequired(schema, v).map((f) => f.key)).toEqual(['layer']);
    expect(missingRequired(schema, { ...v, layer: 'Base Layer' })).toEqual([]);
  });

  it('updates values from each field type', () => {
    let last: FormValues = {};
    render(<Harness onValues={(v) => (last = v)} />);
    fireEvent.change(screen.getByLabelText(/Layer/), { target: { value: 'Middle Layer' } });
    fireEvent.click(screen.getByRole('radio', { name: 'Yes' }));
    fireEvent.click(screen.getByLabelText('Securitisation'));
    expect(last).toEqual({ layer: 'Middle Layer', deposits: 'yes', acts: ['sec'] });
  });

  it('renders a multi field as a fieldset of check chips with its help', () => {
    const withHelp: AttributeSchema = { fields: [{ ...schema.fields[2], help: "Leave out anything you're not sure of." }] };
    render(<DynamicForm schema={withHelp} values={defaults(withHelp)} onChange={() => {}} />);
    expect(screen.getByRole('group', { name: /Activities/ })).toHaveAccessibleDescription("Leave out anything you're not sure of.");
    expect(screen.getByRole('checkbox', { name: 'Securitisation' })).not.toBeChecked();
  });

  it('moves a yes or no answer with the arrow keys, with one tab stop', () => {
    let last: FormValues = {};
    render(<Harness onValues={(v) => (last = v)} />);
    const no = screen.getByRole('radio', { name: 'No' });
    expect(no).toHaveAttribute('tabindex', '0');
    expect(screen.getByRole('radio', { name: 'Yes' })).toHaveAttribute('tabindex', '-1');
    fireEvent.keyDown(no, { key: 'ArrowLeft' });
    expect(last.deposits).toBe('yes');
    expect(screen.getByRole('radio', { name: 'Yes' })).toHaveFocus();
  });
});
