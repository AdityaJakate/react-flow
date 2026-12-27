import { Button } from './Button';

/** Previous and Next for a list the server pages. `page` counts from 0; nothing shows when there is one page. */
export function ServerPager({ page, total, size, onPage }: { page: number; total: number; size: number; onPage: (page: number) => void }) {
  const pages = Math.max(1, Math.ceil(total / size));
  if (pages <= 1) return null;
  return (
    <div className="dt-foot">
      <span>Page {page + 1} of {pages}</span>
      <div className="dt-pager">
        <Button size="sm" disabled={page === 0} onClick={() => onPage(page - 1)}>Previous</Button>
        <Button size="sm" disabled={page >= pages - 1} onClick={() => onPage(page + 1)}>Next</Button>
      </div>
    </div>
  );
}
