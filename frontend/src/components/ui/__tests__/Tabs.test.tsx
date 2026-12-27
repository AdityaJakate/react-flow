import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { rovingIndex } from '../roving';
import { Segmented, TabPanel, Tabs, Toggle } from '../Tabs';

function Reader() {
  const [tab, setTab] = useState('a');
  return (
    <>
      <Tabs id="t" label="Parts" active={tab} onChange={setTab}
            items={[{ id: 'a', label: 'First' }, { id: 'b', label: 'Second' }, { id: 'c', label: 'Third' }]} />
      <TabPanel tabsId="t" active={tab}>Showing {tab}</TabPanel>
    </>
  );
}

describe('Tabs', () => {
  it('ties the panel to its tab', () => {
    render(<Reader />);
    const tab = screen.getByRole('tab', { name: 'First' });
    const panel = screen.getByRole('tabpanel');
    expect(tab).toHaveAttribute('aria-controls', panel.id);
    expect(panel).toHaveAttribute('aria-labelledby', tab.id);
    expect(panel).toHaveAccessibleName('First');
  });

  it('has one tab stop and moves with the arrow, Home and End keys', () => {
    render(<Reader />);
    const [first, second, third] = screen.getAllByRole('tab');
    expect([first, second, third].map((t) => t.tabIndex)).toEqual([0, -1, -1]);

    fireEvent.keyDown(first, { key: 'ArrowRight' });
    expect(second).toHaveFocus();
    expect(second).toHaveAttribute('aria-selected', 'true');
    expect(second.tabIndex).toBe(0);
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Showing b');

    fireEvent.keyDown(second, { key: 'End' });
    expect(third).toHaveFocus();
    fireEvent.keyDown(third, { key: 'ArrowRight' });
    expect(first).toHaveFocus();
    fireEvent.keyDown(first, { key: 'ArrowLeft' });
    expect(third).toHaveFocus();
    fireEvent.keyDown(third, { key: 'Home' });
    expect(first).toHaveAttribute('aria-selected', 'true');
  });
});

it('moves a segmented choice with the arrow keys', () => {
  function Choice() {
    const [v, setV] = useState<'list' | 'diagram'>('list');
    return <Segmented label="View" value={v} onChange={setV} options={[{ value: 'list', label: 'List' }, { value: 'diagram', label: 'Diagram' }]} />;
  }
  render(<Choice />);
  const list = screen.getByRole('radio', { name: 'List' });
  fireEvent.keyDown(list, { key: 'ArrowDown' });
  expect(screen.getByRole('radio', { name: 'Diagram' })).toHaveAttribute('aria-checked', 'true');
  expect(screen.getByRole('radio', { name: 'Diagram' })).toHaveFocus();
});

it('leaves other keys alone', () => {
  expect(rovingIndex('Enter', 0, 3)).toBeUndefined();
  expect(rovingIndex('ArrowDown', 0, 3)).toBeUndefined();
  expect(rovingIndex('ArrowDown', 0, 3, 'both')).toBe(1);
  expect(rovingIndex('ArrowRight', 0, 0)).toBeUndefined();
});

describe('Toggle', () => {
  it('reads its hint with the switch', () => {
    render(<Toggle checked={false} onChange={() => {}} label="Only duties with reports" hint="New and done reports both count." />);
    expect(screen.getByRole('switch', { name: 'Only duties with reports' })).toHaveAccessibleDescription('New and done reports both count.');
  });
});
