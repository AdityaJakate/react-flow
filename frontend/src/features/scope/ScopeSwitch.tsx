import { useLocation } from 'react-router-dom';
import { Segmented } from '../../components/ui';
import { useScope, type Scope } from './scope';

/** The pages that the scope setting changes. */
export const SCOPED_PATHS = ['/overview', '/documents', '/obligations', '/returns'];

const OPTIONS: { value: Scope; label: string }[] = [{ value: 'mine', label: 'Applies to me' }, { value: 'all', label: 'All' }];

/** One switch for the whole site, shown only on the pages it changes and only once an entity is chosen. */
export function ScopeSwitch() {
  const { pathname } = useLocation();
  const { scope, setScope, hasProfile } = useScope();
  if (!hasProfile || !SCOPED_PATHS.includes(pathname)) return null;
  return (
    <div className="scope-switch">
      {/* No visible label: the two options say what they are. Screen readers still hear the group's name. */}
      <Segmented label="Which to show" options={OPTIONS} value={scope} onChange={setScope} />
    </div>
  );
}
