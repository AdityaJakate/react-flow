import { NavLink } from 'react-router-dom';
import { badgeCount } from './reportsAdmin';
import { useNewReportsCount } from './useReports';

/** The Reports link on the editors' subnav, with how many reports are new. No badge when none are. */
export function ReportsNavLink() {
  const { data: count = 0 } = useNewReportsCount();
  return (
    // The name is set whole: a hidden text span next to the badge comes out as "Reports , 3 new" in some browsers.
    <NavLink to="/admin/reports" aria-label={count > 0 ? `Reports, ${count.toLocaleString('en-IN')} new` : undefined}>
      Reports
      {count > 0 && <span className="count" aria-hidden>{badgeCount(count)}</span>}
    </NavLink>
  );
}
