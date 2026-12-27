import { useMemo, useState, type ReactNode } from 'react';
import { Icon } from './Icon';

export type Column<T> = {
  key: string;
  header: string;
  render: (row: T) => ReactNode;
  /** Value used for sorting; leave out to make the column unsortable. */
  sortValue?: (row: T) => string | number | undefined;
  width?: string;
  align?: 'left' | 'right' | 'center';
  /** On a phone each row is a card: 'title' heads the card, 'full' takes its whole width. Others sit two to a line. */
  narrow?: 'title' | 'full';
  /** The header is for screen readers only, as for a column of buttons. */
  hideHeader?: boolean;
};

export type DataTableProps<T> = {
  rows: T[];
  columns: Column<T>[];
  rowKey: (row: T) => string;
  /** Text searched by the table's search box. Leave out to hide the box. */
  searchText?: (row: T) => string;
  searchPlaceholder?: string;
  pageSize?: number;
  initialSort?: { key: string; dir: 'asc' | 'desc' };
  toolbar?: ReactNode;
  /** A line under the toolbar that explains something about the rows. */
  notice?: ReactNode;
  emptyText?: ReactNode;
  onRowClick?: (row: T) => void;
  rowClassName?: (row: T) => string | undefined;
  caption?: string;
  /** Extra class on the table's wrapper, for page-specific layout. */
  className?: string;
  /** Told what is typed in the search box, for a page that acts on it too. */
  onSearchChange?: (q: string) => void;
};

type SortValue = string | number | undefined;

/** Empty values go last whichever way the column is sorted. */
function compareSortValues(x: SortValue, y: SortValue, dir: 1 | -1): number {
  if (x == null && y == null) return 0;
  if (x == null) return 1;
  if (y == null) return -1;
  return (x < y ? -1 : x > y ? 1 : 0) * dir;
}

/** Clicks on these inside a row do their own job and don't also open the row. */
const INTERACTIVE = 'a, button, input, select, textarea, label';

/**
 * Generic sortable, searchable, paginated table used by every list in the app.
 * With onRowClick, a mouse click anywhere on the row opens it; for keyboards and screen readers,
 * put a real button or link in the title cell (TextButton) that does the same.
 */
export function DataTable<T>({ rows, columns, rowKey, searchText, searchPlaceholder = 'Search', pageSize = 10, initialSort,
                               toolbar, notice, emptyText = 'Nothing to show.', onRowClick, rowClassName, caption, className, onSearchChange }: DataTableProps<T>) {
  const [q, setQ] = useState('');
  const [sort, setSort] = useState(initialSort);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(pageSize);

  const filtered = useMemo(() => {
    const needle = q.trim().toLowerCase();
    let out = needle && searchText ? rows.filter((r) => searchText(r).toLowerCase().includes(needle)) : rows;
    const col = sort && columns.find((c) => c.key === sort.key);
    if (col?.sortValue) {
      const dir = sort!.dir === 'asc' ? 1 : -1;
      // Work out each row's sort value once, not on every comparison: some lists have ~20k rows.
      out = out.map((row) => ({ row, key: col.sortValue!(row) }))
        .sort((a, b) => compareSortValues(a.key, b.key, dir))
        .map((x) => x.row);
    }
    return out;
  }, [rows, q, sort, columns, searchText]);

  const pages = Math.max(1, Math.ceil(filtered.length / size));
  const current = Math.min(page, pages - 1);
  const shown = filtered.slice(current * size, current * size + size);

  const toggleSort = (c: Column<T>) => {
    if (!c.sortValue) return;
    setSort((s) => (s?.key === c.key ? { key: c.key, dir: s.dir === 'asc' ? 'desc' : 'asc' } : { key: c.key, dir: 'asc' }));
  };

  return (
    <div className={['dt', className].filter(Boolean).join(' ')}>
      {(searchText || toolbar) && (
        <div className="dt-toolbar">
          {searchText && (
            <label className="search-box">
              <Icon name="search" size={14} />
              <input value={q} onChange={(e) => { setQ(e.target.value); setPage(0); onSearchChange?.(e.target.value); }} placeholder={searchPlaceholder} aria-label={searchPlaceholder} />
            </label>
          )}
          {toolbar && <div className="dt-tools">{toolbar}</div>}
        </div>
      )}
      {notice && <div className="dt-notice">{notice}</div>}
      <div className="dt-scroll">
        <table>
          {caption && <caption className="sr-only">{caption}</caption>}
          <thead>
            <tr>
              {columns.map((c) => {
                const active = sort?.key === c.key;
                return (
                  <th key={c.key} style={{ width: c.width }} className={c.align && `is-${c.align}`}
                      aria-sort={active ? (sort!.dir === 'asc' ? 'ascending' : 'descending') : undefined}>
                    {c.sortValue ? (
                      <button type="button" className={`th-sort ${active ? 'is-active' : ''}`} onClick={() => toggleSort(c)}>
                        {c.header}
                        <span className="sort-arrow">{active ? (sort!.dir === 'asc' ? '▲' : '▼') : '↕'}</span>
                      </button>
                    ) : c.hideHeader ? <span className="sr-only">{c.header}</span> : c.header}
                  </th>
                );
              })}
            </tr>
          </thead>
          <tbody>
            {shown.length === 0 && (
              <tr><td colSpan={columns.length} className="dt-empty">{emptyText}</td></tr>
            )}
            {shown.map((r) => (
              <tr key={rowKey(r)} className={[onRowClick ? 'is-clickable' : '', rowClassName?.(r) ?? ''].join(' ').trim() || undefined}
                  onClick={onRowClick ? (e) => { if (!(e.target as HTMLElement).closest(INTERACTIVE)) onRowClick(r); } : undefined}>
                {columns.map((c) => (
                  <td key={c.key} data-label={c.header} className={[c.align && `is-${c.align}`, c.narrow && `dt-${c.narrow}`].filter(Boolean).join(' ') || undefined}>{c.render(r)}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className="dt-foot">
        <span>{filtered.length === 0 ? '0 rows' : `${current * size + 1} to ${Math.min(filtered.length, (current + 1) * size)} of ${filtered.length}`}</span>
        <div className="dt-pager">
          <label className="dt-size">Rows
            <select value={size} onChange={(e) => { setSize(Number(e.target.value)); setPage(0); }}>
              {[5, 10, 25, 50].map((n) => <option key={n} value={n}>{n}</option>)}
            </select>
          </label>
          <button type="button" className="btn btn-ghost btn-sm" disabled={current === 0} onClick={() => setPage(current - 1)} aria-label="Previous page">
            <Icon name="chevronLeft" size={14} />
          </button>
          <span>Page {current + 1} of {pages}</span>
          <button type="button" className="btn btn-ghost btn-sm" disabled={current >= pages - 1} onClick={() => setPage(current + 1)} aria-label="Next page">
            <Icon name="chevronRight" size={14} />
          </button>
        </div>
      </div>
    </div>
  );
}
