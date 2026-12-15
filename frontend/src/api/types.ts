export type Deadline = { on: string; what: string };

export type DocumentSummary = {
  code: string; type: string; title: string; shortTitle?: string; refNo?: string; issuedOn: string;
  effective?: string; status?: string; addressee?: string; line?: string; sourceUrl?: string; action?: string;
  deadline?: Deadline; applies: boolean; reason?: string;
  /** The regulator's list this document is catalogued from, e.g. "Regulation · Commercial Banks". */
  source?: string; sourceListUrl?: string;
};

export type Obligation = {
  code: string; documentCode: string; documentTitle: string; para?: string; title: string; plain?: string;
  quote?: string; steps: string[]; priority: 'High' | 'Medium' | 'Low' | string; dueOn?: string;
  /** "ai" when the AI read it from the text, "editor" when a person wrote it. */
  source?: string;
};

export type PenaltyNote = { text: string; paras: string[] };

export type Penalty = {
  code: string; orderDate: string; pressDate?: string; pressUrl?: string; entityName: string; amountLakh?: number;
  finding?: string; documentCode?: string; documentTitle?: string; para?: string; ruleNote?: string; steps: string[];
};

export type View = {
  entityType?: string; entityTypeName?: string; loaded: boolean;
  documents: DocumentSummary[]; obligations: Obligation[]; penalties: Penalty[];
};

export type FieldOption = string | { value: string; label: string };
export type SchemaField = {
  key: string; label: string; type: 'select' | 'yesno' | 'multi' | 'text';
  options?: FieldOption[]; required?: boolean; help?: string; default?: string;
};
export type AttributeSchema = { fields: SchemaField[] };

export type EntityType = { code: string; name: string; description?: string; regulator: string; loaded: boolean; attributeSchema: AttributeSchema };
export type Meta = { regulators: { code: string; name: string; website?: string }[]; entityTypes: EntityType[] };

export type Paragraph = {
  no: string; heading?: string; text?: string; plain?: string; note?: string;
  history?: { what: string; when: string }[]; refs?: string[]; changeLabel?: string;
};
export type Chapter = { code: string; name: string; ruleLabel?: string; paragraphs: Paragraph[] };
export type Link = { relation: string; direction: 'in' | 'out'; code: string; type: string; title: string; issuedOn: string; status?: string };
export type Comparison = { oldLabel: string; newLabel: string; line?: string; rows: { para: string; kind: string; oldText?: string; newText?: string; note?: string }[] };

export type DocumentDetail = {
  document: DocumentSummary; preamble?: string; summary: string[]; summaryKind?: string; todos: string[];
  versions: { label: string; dated: string; note?: string; current: boolean }[];
  chapters: Chapter[]; links: Link[]; comparison?: Comparison; obligations: Obligation[]; penalties: Penalty[];
  whatChanged?: string; penaltyNotes?: PenaltyNote[]; aiModel?: string;
};

export type SearchHit = { documentCode: string; documentTitle: string; para?: string; heading?: string; snippet: string; rank: number };

export type Profile = Record<string, string | string[]> & { entityType?: string };
