import { fireEvent, render, screen, within } from '@testing-library/react';
import { vi } from 'vitest';
import { DataTable, type Column } from '../DataTable';

type Row = { id: string; name: string; n: number };
const rows: Row[] = Array.from({ length: 25 }, (_, i) => ({ id: String(i), name: `Item ${String(i).padStart(2, '0')}`, n: i }));
const columns: Column<Row>[] = [
  { key: 'name', header: 'Name', render: (r) => r.name, sortValue: (r) => r.name },
  { key: 'n', header: 'Number', render: (r) => r.n, sortValue: (r) => r.n },
];
const bodyRows = () => within(screen.getAllByRole('rowgroup')[1]).getAllByRole('row');

describe('DataTable', () => {
  it('shows one page of rows', () => {
    render(<DataTable rows={rows} columns={columns} rowKey={(r) => r.id} pageSize={10} />);
    expect(bodyRows()).toHaveLength(10);
  });

  it('filters with the search box', () => {
    render(<DataTable rows={rows} columns={columns} rowKey={(r) => r.id} searchText={(r) => r.name} />);
    fireEvent.change(screen.getByPlaceholderText('Search'), { target: { value: 'Item 2' } });
    expect(bodyRows()).toHaveLength(5); // Item 20 to Item 24
  });

  it('sorts when a header is pressed', () => {
    render(<DataTable rows={rows} columns={columns} rowKey={(r) => r.id} initialSort={{ key: 'n', dir: 'asc' }} />);
    expect(bodyRows()[0]).toHaveTextContent('Item 00');
    fireEvent.click(screen.getByRole('button', { name: /Number/ }));
    expect(bodyRows()[0]).toHaveTextContent('Item 24');
  });

  it('works out each sort value once per row, and puts empty values last both ways', () => {
    const value = vi.fn((r: Row) => (r.n % 5 === 0 ? undefined : r.n));
    const counted: Column<Row>[] = [{ key: 'n', header: 'Number', render: (r) => r.n, sortValue: value }];
    render(<DataTable rows={rows} columns={counted} rowKey={(r) => r.id} pageSize={25} initialSort={{ key: 'n', dir: 'asc' }} />);
    expect(value).toHaveBeenCalledTimes(rows.length);
    expect(bodyRows()[0]).toHaveTextContent('1');
    expect(bodyRows()[24]).toHaveTextContent('20');
    fireEvent.click(screen.getByRole('button', { name: /Number/ }));
    expect(bodyRows()[0]).toHaveTextContent('24');
    expect(bodyRows()[19]).toHaveTextContent('1');
    expect(bodyRows()[20]).toHaveTextContent('0');
  });

  it('shows the empty text', () => {
    render(<DataTable rows={[]} columns={columns} rowKey={(r) => r.id} emptyText="Nothing here" />);
    expect(screen.getByText('Nothing here')).toBeInTheDocument();
  });

  it('opens a row on a mouse click, but leaves buttons in it to do their own job', () => {
    const open = vi.fn();
    const own = vi.fn();
    const withButton: Column<Row>[] = [...columns, { key: 'act', header: '', render: (r) => <button type="button" onClick={() => own(r.id)}>Act {r.id}</button> }];
    render(<DataTable rows={rows.slice(0, 2)} columns={withButton} rowKey={(r) => r.id} onRowClick={(r) => open(r.id)} />);
    fireEvent.click(screen.getByText('Item 00'));
    expect(open).toHaveBeenCalledWith('0');
    fireEvent.click(screen.getByRole('button', { name: 'Act 1' }));
    expect(own).toHaveBeenCalledWith('1');
    expect(open).toHaveBeenCalledTimes(1);
    // Keyboards use the button or link in the row, so the row itself is not another tab stop.
    expect(bodyRows()[0]).not.toHaveAttribute('tabindex');
  });

  it('shows a notice under the toolbar', () => {
    render(<DataTable rows={rows} columns={columns} rowKey={(r) => r.id} notice="About these rows" />);
    expect(screen.getByText('About these rows')).toBeInTheDocument();
  });
});

it('tells the page what is typed in the search box', () => {
  const onSearchChange = vi.fn();
  render(<DataTable rows={rows} columns={columns} rowKey={(r) => r.id} searchText={(r) => r.name} onSearchChange={onSearchChange} />);
  fireEvent.change(screen.getByRole('textbox', { name: 'Search' }), { target: { value: 'Item 1' } });
  expect(onSearchChange).toHaveBeenCalledWith('Item 1');
});
