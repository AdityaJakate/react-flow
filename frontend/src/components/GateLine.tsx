import type { GateState } from '../api/types';
import { gateText } from '../features/trust/gate';

/** Whether the register has passed its checks: a banner while it hasn't, a quiet line once it has. */
export function GateLine({ gate, onlyUnmet }: { gate?: GateState; onlyUnmet?: boolean }) {
  if (!gate || (onlyUnmet && gate.met)) return null;
  return gate.met ? <p className="small muted gate-line">{gateText(gate)}</p> : <p className="banner small gate-line">{gateText(gate)}</p>;
}
