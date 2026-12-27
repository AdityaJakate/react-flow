import type { GateState } from '../../api/types';

/** The one line that says whether the register has passed its checks, in the words the exports use. */
export const gateText = (gate: GateState) => gate.line;

/** The gate is known and not yet met. */
export const gateUnmet = (gate?: GateState): gate is GateState => !!gate && !gate.met;
