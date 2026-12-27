import { NavLink } from 'react-router-dom';
import { useScope } from '../scope/scope';

export const RETURNS_PATH = '/returns';

/** The two lists under Obligations: duties, and RBI's returns. The rail keeps Obligations lit on both. */
export function RegisterSubnav() {
  const { link } = useScope();
  return (
    <nav className="subnav" aria-label="Obligations">
      <NavLink to={link('/obligations')} end>Duties</NavLink>
      <NavLink to={link(RETURNS_PATH)}>Returns to RBI</NavLink>
    </nav>
  );
}
