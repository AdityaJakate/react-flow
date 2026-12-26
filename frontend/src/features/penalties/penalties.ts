import type { EntityGroup, PenaltiesResult, PenaltyGroup, PenaltyPower, PenaltyRow } from '../../api/types';

/** The address keys: `/penalties?entity=NBFC&theme=doc:md-1`. */
export const ENTITY_PARAM = 'entity';
export const THEME_PARAM = 'theme';

export const ENTITY_GROUPS: EntityGroup[] = ['BANK', 'COOP_BANK', 'RRB', 'NBFC', 'HFC', 'PSO', 'OTHER'];

/** The group an address asks for; anything else is no filter (the server would refuse it). */
export const entityGroupOf = (v?: string): EntityGroup | undefined => (ENTITY_GROUPS.includes(v as EntityGroup) ? (v as EntityGroup) : undefined);

/** "8 penalties loaded for NBFCs; too few to read a trend." The server's words, as a sentence. */
export const sampleLine = (r: Pick<PenaltiesResult, 'sampleNote'>) => (r.sampleNote.endsWith('.') ? r.sampleNote : `${r.sampleNote}.`);

/** A group's label inside a sentence: "banks", "co-operative banks", but "NBFCs" keeps its capitals. */
export function groupNoun(g: Pick<PenaltyGroup, 'code' | 'label'>): string {
  if (g.code === 'OTHER') return "entities we can't place from the name";
  return /^[A-Z]{2}/.test(g.label) ? g.label : g.label.charAt(0).toLowerCase() + g.label.slice(1);
}

/** "RBI's power to penalise NBFCs: Reserve Bank of India Act, 1934, Section 58G(1)(b) read with Section 58B(5)(aa)." */
export const powerLine = (g: Pick<PenaltyGroup, 'code' | 'label'>, p: Pick<PenaltyPower, 'act' | 'section'>) =>
  `RBI's power to penalise ${groupNoun(g)}: ${p.act}, ${p.section}.`;

/** For a group with no checked section: say so rather than guess. */
export const uncheckedPowerLine = (g: Pick<PenaltyGroup, 'code' | 'label'>) =>
  `We haven't checked which section lets RBI penalise ${groupNoun(g)} yet.`;

/** The words of the link to where the Act's text was read, and what screen readers hear it opens. */
export function actSourceLink(url: string): { text: string; opens: string } {
  let host = '';
  try { host = new URL(url).hostname; } catch { /* not an address: the fallback words */ }
  if (/(^|\.)rbi\.org\.in$/.test(host)) return { text: "Read the Act on RBI's website", opens: "opens RBI's website" };
  if (/indiacode/.test(host)) return { text: 'Read it on India Code', opens: 'opens a government website' };
  if (/\.gov\.in$|\.nic\.in$/.test(host)) return { text: "Read it on the Government's website", opens: 'opens a government website' };
  return { text: "Read the Act's text", opens: 'opens another website' };
}

/** Our paragraph mapping for a row: "KYC Directions · para 12", or that it isn't mapped. */
export function mappingText(r: Pick<PenaltyRow, 'documentTitle' | 'para'>): string {
  if (!r.documentTitle) return 'Not mapped';
  return r.para ? `${r.documentTitle} · para ${r.para}` : r.documentTitle;
}

/** What the page's search box looks through. */
export const penaltySearchText = (r: PenaltyRow) => [r.entityName, r.finding, r.documentTitle, r.entityGroupLabel].filter(Boolean).join(' ');
