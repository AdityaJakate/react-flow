import { fireEvent, render, screen, within } from '@testing-library/react';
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

  it('shows the empty text', () => {
    render(<DataTable rows={[]} columns={columns} rowKey={(r) => r.id} emptyText="Nothing here" />);
    expect(screen.getByText('Nothing here')).toBeInTheDocument();
  });
});
