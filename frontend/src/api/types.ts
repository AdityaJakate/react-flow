import type { AccuracyMeasure, TrustMetrics } from './admin';

export type Deadline = { on: string; what: string };

/** The document's status, worked out from its dates by the server. */
export type StatusKind = 'ISSUED' | 'IN_FORCE_FROM' | 'IN_FORCE' | 'PARTLY_IN_FORCE' | 'AMENDED'
  | 'SUPERSEDED' | 'REPEALED' | 'WITHDRAWN' | 'DRAFT';

export type DocRef = { code: string; title: string; issuedOn: string };

export type DocumentSummary = {
  code: string; type: string; title: string; shortTitle?: string; refNo?: string; issuedOn: string;
  /** RBI's own wording for when it takes effect. */
  effective?: string;
  /** The computed label, e.g. "In force", "In force from 1 Jan 2027", "Withdrawn". */
  status: string;
  statusKind: StatusKind;
  /** The editors' free-text note that used to be the status. */
  statusNote?: string;
  addressee?: string; line?: string; sourceUrl?: string; action?: string;
  deadline?: Deadline; applies: boolean; reason?: string;
  /** How well your answers match its rule. Older servers send only `applies`. */
  match?: Match;
  /** The answers behind `match`, one line per question the rule reads. */
  matchReasons?: MatchReason[];
  /** The regulator's list this document is catalogued from, e.g. "Regulation · Commercial Banks". */
  source?: string; sourceListUrl?: string;
  effectiveOn?: string;
  /** May be missing when the end is known but not its date, or in the future for a document still in force. */
  endedOn?: string;
  endedBy?: DocRef;
  endedNote?: string;
  endedSourceUrl?: string;
  updatedAsOn?: string;
  /** In force now or later; false for drafts and ended documents. */
  live: boolean;
  /** When the document was added to RBI Simplify (an instant). */
  addedAt?: string;
  /** Drafts only: the last day for comments, when known. */
  commentBy?: string;
};

export type Match = 'applies' | 'partly' | 'not_matched';
/** One condition of a rule, worded for readers. */
export type MatchReason = {
  /** The rule attribute: "entityType", "layer", "activities"… */
  attr: string;
  /** The setup question's label: "Entity type", "What you do". */
  question: string;
  /** Your answer as a label; absent when not answered. */
  yourAnswer?: string;
  /** "One of: Middle Layer, Upper Layer", "Includes: Distribute insurance"… */
  ruleNeeds: string;
  met: boolean;
  /** Whose rule it is; chapter and obligation rules only explain "partly". */
  scope: 'document' | 'chapter' | 'obligation';
};
/** One answer a rule reads; `answer` absent when not answered. */
export type ProfileAnswer = { attr: string; question: string; answer?: string };

export type DueKind = 'fixed' | 'recurring' | 'event' | 'ongoing' | 'undated' | 'takes_effect';
export type DueFrequency = 'daily' | 'weekly' | 'fortnightly' | 'monthly' | 'quarterly' | 'half_yearly' | 'annual';

/** When a duty is due, read from RBI's wording. */
export type DueRule = {
  kind: DueKind;
  frequency?: DueFrequency;
  /** Only for calendar days or weeks. */
  withinDays?: number;
  /** What starts the clock ("classification"), or the whole wording ("At sanction"). */
  event?: string;
  dueOn?: string;
  effectiveFrom?: string;
  /** "March 31" from "as on March 31": a text, not a date. */
  referenceDate?: string;
  /** The wording as written. */
  text?: string;
  /** First cited paragraph. */
  para?: string;
};

/**
 * SECOND_CHECK_PENDING (phase 2): an editor changed a meaning word, number, date or citation, or rejected a high-risk
 * duty, and a second editor hasn't checked it yet. Older servers never send it.
 * AUTO_CHECKED: AI wrote it and it passed the rule-based checks (exact sentence, numbers and dates, meaning words, due
 * rule), but no person has read it. Older servers never send it.
 */
export type SourceKind = 'RBI_TEXT' | 'AI_UNCHECKED' | 'AUTO_CHECKED' | 'REVIEWED' | 'OUR_MAPPING' | 'SECOND_CHECK_PENDING';
/**
 * Who wrote a piece of text and whether a person has checked it. REVIEWED with no reviewedBy means an editor.
 * `address` (REVIEWED only, newer servers): the clause the editor checked, such as "Para 5.2(b)" or "Ch IV, 2(1)(b)".
 */
export type SourceTag = {
  kind: SourceKind; reviewedBy?: string; reviewedAt?: string; address?: string;
  /** SECOND_CHECK_PENDING only (phase 2): what waits ("edit", "high_risk_accept"…), as the server's SourceTagView sends it. */
  secondCheckReason?: string;
};

/**
 * The rule-based checks on one AI duty. Each is true (passed), false (failed) or null (can't check: RBI's text isn't
 * stored). The server leaves null fields out of its JSON, so a missing field inside a sent object means null too.
 * Older servers leave the whole object out.
 */
export type DutyChecks = {
  /** The quote is the exact sentence at its offsets in the cited paragraph. */
  sentenceFound?: boolean | null;
  /** Every number, amount, date, day count and section reference in the duty is in the cited text. */
  factsMatch?: boolean | null;
  /** Words whose direction matters (shall, may, not less than, provided that…) keep their direction in the plain line. */
  meaningKept?: boolean | null;
  /** The due wording was read by the due-date rules (or there is none). */
  dueRead?: boolean | null;
  /**
   * One plain sentence per problem found, as the server words them: "Not in RBI's text: 21 days, ₹1 crore",
   * "Meaning word dropped: provided that", "Meaning flipped: shall became may", "Can't check: RBI's text isn't stored."
   */
  problems?: string[];
};

/** What kind of duty it is. 'process' is also the fallback when no rule matched. */
export type DutyType = 'policy' | 'return' | 'disclosure' | 'board_approval' | 'process' | 'prohibition' | 'records';
/** Who in the entity the duty names. */
export type DutyFunction = 'board' | 'acb' | 'rmc' | 'alco' | 'itsc_ciso' | 'cco' | 'principal_officer'
  | 'nodal_officer' | 'internal_audit' | 'credit' | 'ops';
/** Who sorted the duty: our keyword rules, the AI (checked as valid), or an editor. */
export type ClassifiedBy = 'rules' | 'ai' | 'editor';

export type Obligation = {
  code: string; documentCode: string; documentTitle: string; para?: string; title: string; plain?: string;
  /** RBI's own words. Only sent once checked against the stored text. */
  quote?: string;
  steps: string[]; dueOn?: string;
  /** Older servers may leave these out. */
  dutyType?: DutyType;
  functions?: DutyFunction[];
  classifiedBy?: ClassifiedBy;
  /** Our mapping, never RBI's words: a penalty or the text's own penalty note touches a paragraph this duty cites. */
  penalisedTheme?: boolean;
  /** "ai" when the AI read it from the text, "editor" when a person wrote it. */
  source?: string;
  /** Its document is in force (now or later) and the duty hasn't been dropped. */
  live: boolean;
  sourceTag: SourceTag;
  quoteTag?: 'RBI_TEXT';
  due?: DueRule;
  retiredAt?: string;
  /** Whose rule says who the duty covers: the document's ("inherited") or an editor's own. Older servers leave it out. */
  applicabilityFrom?: ApplicabilityFrom;
  /** The clause the duty cites, in full: "Ch IV, 2(1)(b)" or "Para 5.1". Older servers leave it out. */
  address?: string;
  /** The rule-based checks. Older servers leave it out. */
  checks?: DutyChecks;
  /** Who must do it (phase 2). Older servers leave it out; missing means the entity. */
  bearer?: Bearer;
  /** The document's issue date, the day the duty is in force from, and its first due date (all YYYY-MM-DD, phase 2). */
  issuedOn?: string; inForceFrom?: string; firstDueOn?: string;
  /**
   * Phase 3 (E5): the defined terms its quote and plain line use. Sent on a document's own obligations
   * (`GET /api/documents/{code}`), never on the register (`/api/view`).
   */
  terms?: DefinedTermRef[];
  /** Phase 3 (E7): a sentence of RBI's that may narrow who it covers. */
  carveOut?: CarveOut | null;
  /** Phase 3 (E6): where a retired duty went. */
  successor?: Successor | null;
  /** Phase 3: why it went back to check, as on review items (rbi_text_changed, amendment_applied…). */
  reopenedReason?: string;
};

/** Who must do a duty: the regulated entity, RBI, the customer, the auditor, or another body. */
export type Bearer = 'entity' | 'rbi' | 'customer' | 'auditor' | 'other_body';

/** `carve_out` (phase 3, E7): narrowed by RBI's own sentence, once an editor confirmed it. */
export type ApplicabilityFrom = 'inherited' | 'editor' | 'carve_out';

/** A date when rules take effect, kept apart from the register. Document events have no obligationCode. */
export type TakesEffectEvent = { documentCode: string; documentTitle: string; obligationCode?: string; title: string; on?: string };

export type ChangeKind = 'added' | 'changed' | 'retired' | 'reviewed';
export type Change = {
  obligationCode: string; obligationTitle: string; kind: ChangeKind;
  effectiveFrom?: string; changedAt: string;
  /** Only for "changed"; keys among title, plain, quote, para, due, dutyType, functions, applicability. */
  fields?: Record<string, { old?: string; new?: string }>;
};

/** A register change from the site-wide feed (/api/changes): a Change with the document that caused it. */
export type SiteChange = Change & { documentCode: string; documentTitle: string };

/** `direction_power`: the note says which section the Directions are made under; shown as "What the text says", never as the penalty section. */
export type PenaltyNoteKind = 'direction_power' | 'consequence';
export type PenaltyNote = { text: string; paras: string[]; kind?: PenaltyNoteKind };

export type Penalty = {
  code: string; orderDate: string; pressDate?: string; pressUrl?: string; entityName: string; amountLakh?: number;
  finding?: string; documentCode?: string; documentTitle?: string; para?: string; ruleNote?: string; steps: string[];
};

export type View = {
  entityType?: string; entityTypeName?: string; loaded: boolean;
  documents: DocumentSummary[]; obligations: Obligation[]; penalties: Penalty[];
  /** Takes-effect dates, sorted by date, past ones included. */
  events: TakesEffectEvent[];
};

export type FieldOption = string | { value: string; label: string };
export type SchemaField = {
  key: string; label: string; type: 'select' | 'yesno' | 'multi' | 'text';
  options?: FieldOption[]; required?: boolean; help?: string; default?: string;
};
export type AttributeSchema = { fields: SchemaField[] };

/** How much is written up for a type: edited by a person, AI only, or nothing loaded. */
export type Coverage = 'edited' | 'ai_only' | 'none';
export type EntityType = {
  code: string; name: string; description?: string; regulator: string; loaded: boolean; attributeSchema: AttributeSchema;
  coverage?: Coverage;
};
export type Meta = {
  regulators: { code: string; name: string; website?: string }[]; entityTypes: EntityType[];
  /** The latest date RBI's text was read, over all published documents. */
  rbiTextReadOn?: string;
};

export type ParagraphNoticeKind = 'Changed' | 'Inserted' | 'Deleted' | 'Repealed';
/** Another document that changes this paragraph. */
export type ParagraphNotice = {
  documentCode: string; title: string;
  /** When that change is in force; absent when not given. */
  effectiveOn?: string;
  statusKind: StatusKind;
  kind: ParagraphNoticeKind;
  /** Whether that change is in force on the date the page is worked out for. Older servers leave it out. */
  inForceOnDate?: boolean;
};

export type Paragraph = {
  no: string; heading?: string; text?: string; plain?: string; note?: string;
  history?: { what: string; when: string }[]; refs?: string[]; changeLabel?: string;
  /** Sorted soonest first, undated last. Absent when there are none. */
  notices?: ParagraphNotice[];
  /** When it starts: its own date, else the document's, never before an amendment that inserts it. Absent for drafts. */
  inForceFrom?: string;
  /** Whether it had started on the date the page is worked out for. Older servers leave it out. */
  inForceOnDate?: boolean;
  // Phase 3 (E3). Older servers leave these out.
  /** The version's key inside the document ("c2/5.2"): only for asking for the paragraph's history, never shown. */
  address?: string;
  /** The version shown: who wrote it and from when. */
  version?: ParagraphVersion;
  /** As-on view only: the first change after the date. */
  changedSince?: ParagraphChange;
  /** As-on view only: the day it stopped being in force. The current view never holds deleted paragraphs. */
  deletedOn?: string;
};
/** `madeBy`: read from RBI's page, written here before versions existed, or written by applying an amendment. */
export type ParagraphVersion = {
  validFrom?: string; validTo?: string | null; madeBy?: 'import' | 'editor' | 'amendment' | string;
  amendmentCode?: string; amendmentTitle?: string;
  /** How many versions the paragraph has in all; 1 means it never changed. */
  versions?: number;
};
export type ParagraphChange = {
  on?: string; kind: 'changed' | 'deleted' | string; by?: 'amendment' | 'import' | string;
  amendmentCode?: string; amendmentTitle?: string;
};
/** GET /api/documents/{code}/paragraphs/history?address=…: every version, oldest first. */
export type ParagraphHistory = {
  document: string; address: string; no?: string;
  versions: (ParagraphVersion & { text: string; sha?: string; sourceUrl?: string; fetchedAt?: string })[];
};
export type Chapter = { code: string; name: string; ruleLabel?: string; paragraphs: Paragraph[] };
export type Link = {
  relation: string; direction: 'in' | 'out'; code: string; type: string; title: string; issuedOn: string;
  /** Computed label, as on DocumentSummary, worked out for the page's date. */
  status: string; statusKind: StatusKind;
  /** The other document's effective date. */
  effectiveOn?: string;
};

/** The date a document is worked out for. Nothing is stored: the server works it out from the dates it holds. */
export type AsOn = {
  date: string;
  isToday: boolean;
  /** "Worked out from the dates we hold; it is not a record of what this site showed on that date." */
  note: string;
  /** Documents that change this one, in force on the date. */
  amendmentsInForce: Link[];
  /** The same, not yet in force on the date (or undated drafts). */
  amendmentsNotYet: Link[];
  // Phase 3 (E3). Older servers leave these out.
  /** The paragraphs are the versions valid on `date` (false on today's view). */
  textAsOn?: boolean;
  /** Paragraphs changed, deleted or added after `date` (added ones aren't in the chapters). */
  changedSince?: number; deletedSince?: number; insertedSince?: number;
  /** The earliest day any version of the text is held; null when no text is stored. */
  textFrom?: string | null;
};
export type CompareRow = { para: string; kind: string; oldText?: string; newText?: string; note?: string };
export type Comparison = { oldLabel: string; newLabel: string; line?: string; rows: CompareRow[] };

export type DocumentDetail = {
  document: DocumentSummary; preamble?: string; summary: string[]; summaryKind?: string; todos: string[];
  versions: { label: string; dated: string; note?: string; current: boolean }[];
  chapters: Chapter[]; links: Link[]; comparison?: Comparison; obligations: Obligation[]; penalties: Penalty[];
  whatChanged?: string; penaltyNotes?: PenaltyNote[]; aiModel?: string;
  /** Changes to the register this document caused, newest first. */
  changes: Change[];
  /** When this document's text was read from RBI's page. */
  textReadOn?: string;
  /** The date the page is worked out for. Older servers leave it out. */
  asOn?: AsOn;
  /** RBI's FAQs linked to its paragraphs and to the document as a whole. Older servers leave it out. */
  faqs?: DocumentFaqs;
  /** Phase 3 (E3/E6): duties retired because an amendment deleted their paragraph, newest first, each with `successor`. */
  retiredObligations?: Obligation[];
};

export type SearchHit = { documentCode: string; documentTitle: string; para?: string; heading?: string; snippet: string; rank: number };

export type Profile = Record<string, string | string[]> & { entityType?: string };

/** A document an impact note's document changes, repeals or updates. */
export type AmendedDocument = {
  document: DocRef; type: string; status: string; statusKind: StatusKind;
  relation: 'Changes' | 'Repeals' | 'Updates' | string;
  /** Paragraph labels verbatim from the comparison; empty when none is stored. */
  paragraphs: string[];
};

export type EffectiveDates = {
  /** RBI's own wording. */
  effective?: string; effectiveOn?: string; endedOn?: string;
  /** Paragraphs whose date differs from the document's. */
  paragraphs: { para: string; from: string }[];
  takesEffect: { obligationCode: string; title: string; on?: string }[];
};

/** `attributed` false: the compared document is changed by several documents and this row can't be tied to this one. */
export type TextChangeRow = CompareRow & { attributed: boolean };
export type ComparedText = {
  document: DocRef; oldLabel?: string; newLabel?: string; line?: string;
  /** Who wrote the rows: editors paraphrase, so this is not RBI's verbatim text. */
  sourceTag: SourceTag;
  rows: TextChangeRow[];
};
export type TextChanges = { comparisons: ComparedText[]; reason?: string };

export type ImpactObligation = {
  obligation: Obligation;
  /** The obligation's own rule against your answers; absent without a profile. */
  appliesToYou?: boolean;
  changedAt: string; effectiveFrom?: string;
  fields?: Record<string, { old?: string; new?: string }>;
};

/** Our reading of the text, not RBI's: always tagged OUR_MAPPING. */
export type ImpactSignal = {
  found: boolean; tag: SourceTag;
  basis: { code: string; title: string; para?: string; sourceTag: SourceTag; matched: string }[];
};

export type ImpactApplies = 'yes' | 'partly' | 'no';

/** A one-page draft of what a notification changes, for printing. */
export type ImpactNote = {
  document: DocumentSummary;
  department?: string; departmentCode?: string;
  amends: AmendedDocument[];
  effectiveDates: EffectiveDates;
  /** Absent when no entity type is chosen. */
  applies?: ImpactApplies;
  matchReasons: MatchReason[];
  answersUsed: ProfileAnswer[];
  textChanges: TextChanges;
  obligations: { added: ImpactObligation[]; changed: ImpactObligation[]; retired: ImpactObligation[] };
  boardApproval: ImpactSignal;
  reportingToRbi: ImpactSignal;
  aiParts: boolean;
  summary: string[]; summaryKind?: string; whatChanged?: string;
  generatedOn: string; textReadOn?: string;
  disclaimer: string;
};

/**
 * One check of the trust gate, as the admin Accuracy page lists it. `reportedOnly`: shown, but not yet part of the gate
 * (documentsCapHit in phase 1).
 */
export type GateCheck = {
  key: string; label: string; value: number | string; target?: string; met: boolean; reportedOnly?: boolean;
  /** The documents the check is about (cap hit, extraction incomplete), when the server names them. */
  codes?: string[];
};

/** Whether the register has passed its checks. `line` is the one sentence the exports and the admin show. */
export type GateState = {
  met: boolean; reasons: string[]; line: string;
  /** Each check with its figure. Newer servers only; the Accuracy page works it out from `metrics` otherwise. */
  checks?: GateCheck[];
};

/**
 * Whether the weekly email can be offered here, and the register's checks (`gate`, sent whether or not mail is set up),
 * which the sign-up card and the Export menu show. Older servers leave `gate` out.
 */
export type DigestAvailability = { available: boolean; gate?: GateState };
export type DigestConfirmResult = { status: 'confirmed' | 'invalid' };

/** How much of one entity type's register an editor has checked. */
export type ReviewCoverage = {
  entityType: string; name: string; liveDuties: number; reviewed: number;
  /** One decimal; 0 when there are no live duties. */
  percent: number;
  targetPercent?: number; targetBy?: string; note?: string;
};

/** What a reader says looks wrong (phase 2). */
export type ReportType = 'date_or_deadline' | 'who_it_covers' | 'meaning_changed' | 'missing_duty' | 'other';
/** Where a report is, as the reader's tracking page shows it (phase 2). */
export type ReportProgress = 'received' | 'being_checked' | 'fixed' | 'no_change';

/** `type` is sent to newer servers; older ones ignore it, so `message` always says what is wrong in words too. */
export type ErrorReportRequest = { obligationCode: string; message: string; contact?: string; type?: ReportType };
/** POST /api/reports: newer servers answer with a tracking token; older ones send nothing. */
export type ReportReceipt = { token?: string };
/** GET /api/reports/{token}: where a report is, with the server's own labels. Never the message or the contact. */
export type ReportTracking = {
  type?: ReportType; typeLabel?: string;
  status: ReportProgress; statusLabel?: string;
  /** The editor's note to the reader. */
  statusNote?: string | null;
  /** Instants. */
  createdAt?: string; statusChangedAt?: string | null; closedAt?: string | null;
  obligationCode?: string; obligationTitle?: string; documentCode?: string; documentTitle?: string;
};

export type CrosswalkSource = 'md_annex' | 'withdrawn_list' | 'editor';
export type CrosswalkDestination = {
  code: string; type: string; title: string; refNo?: string; issuedOn: string;
  status: string; statusKind: StatusKind; live: boolean;
};
export type CrosswalkRow = {
  id: number;
  /** RBI's circular number, as RBI printed it. */
  oldRefNo?: string; oldDate?: string; oldTitle?: string;
  source: CrosswalkSource; sourceLabel: string; sourceUrl?: string; readOn?: string;
  /** Absent for rows only on RBI's withdrawn list, and when the destination is not in our library. */
  to?: CrosswalkDestination;
  toPara?: string;
  onWithdrawnList: boolean; withdrawnListSection?: string;
  /** The department RBI's withdrawn list names for the circular, when it does. */
  oldDepartment?: string;
};
export type CrosswalkSourceSummary = { source: CrosswalkSource; sourceLabel: string; rows: number; url?: string; readOn?: string };
export type CrosswalkResult = { q: string; total: number; limit: number; rows: CrosswalkRow[]; sources: CrosswalkSourceSummary[] };

export type ReturnDuty = { code: string; title: string; documentCode: string; documentTitle: string; para?: string };
/** One row of RBI's List of Returns Submitted to RBI. RBI's list gives no due dates. */
export type RbiReturn = {
  id: number; sno: string; code?: string; name: string; frequency?: string; department?: string;
  filer?: string; mode?: string; entityGroup?: string; footnote?: string;
  /** Our reading of `filer`, not RBI's. */
  entityTypes: string[];
  sourceUrl: string; readOn: string;
  /** Our mapping. */
  duties: ReturnDuty[];
  /** Absent until an editor has checked when it is due. */
  due?: ReturnDue;
};
export type ReturnsResult = {
  entityType?: string; total: number; linkedDuties: number; rows: RbiReturn[];
  sources: { url: string; readOn: string; rows: number }[];
  note: string;
  /** Rows with an editor-checked due rule. Older servers leave it out. */
  checked?: number;
};

/** When a return is due, as an editor read it from RBI's paragraph. Only checked rules are ever sent. */
export type ReturnDue = {
  kind: Exclude<DueKind, 'undated'>;
  frequency?: DueFrequency;
  withinDays?: number;
  event?: string;
  dueOn?: string;
  referenceDate?: string;
  /** The editor's wording, as typed: RBI's words from the paragraph. */
  text: string;
  para: string;
  documentCode: string;
  documentTitle: string;
  /** The site's due words, as for duties: "Every quarter, by the 15th of the month after each quarter". */
  words: string;
  /** true: found word for word in RBI's stored text; false: not found; absent: that paragraph's text isn't stored. */
  wordingInText?: boolean;
  nextDueOn?: string;
  /** In the returns calendar: a set day each month, quarter, half year or year, or a fixed future date. */
  inCalendar: boolean;
  checkedBy: string;
  checkedAt: string;
};

/** Our mapping of a penalised entity's name to a group of entity types. */
export type EntityGroup = 'BANK' | 'COOP_BANK' | 'RRB' | 'NBFC' | 'HFC' | 'PSO' | 'OTHER';

/** A section of an Act RBI fines a group under. Only rows an editor checked against the Act's text are sent. */
export type PenaltyPower = { act: string; section: string; label: string; sourceUrl: string; readOn: string };

export type PenaltyGroup = {
  code: EntityGroup; label: string; entityTypes: string[];
  /** Penalties loaded for the group, whatever the filters. */
  count: number;
  powers: PenaltyPower[];
};

export type PenaltyTheme = { key: string; label: string; kind: 'document' | 'duty_type'; count: number };

export type PenaltyRow = Penalty & {
  entityGroup: EntityGroup; entityGroupLabel: string;
  themes: { key: string; label: string }[];
  /** Present with `para`: the paragraph is our mapping, not RBI's order. */
  paraTag?: 'OUR_MAPPING';
  /** The document's AI notes on the sections its Directions are made under. Never the penalty section. */
  textSays: PenaltyNote[];
};

export type PenaltiesResult = {
  entityGroup?: EntityGroup; theme?: string;
  total: number; shown: number;
  /** "8 penalties loaded for NBFCs; too few to read a trend" */
  sampleNote: string;
  tooFewForTrend: boolean;
  /** The filtered group's checked sections; [] without a group filter. */
  powers: PenaltyPower[];
  groups: PenaltyGroup[];
  themes: PenaltyTheme[];
  rows: PenaltyRow[];
  mappingNote: string;
};

export type FaqLinkKind = 'rbi_cites' | 'our_mapping';
/** Why an FAQ is linked here: RBI's answer names it ("RBI text"), or we matched it by title words ("Our mapping"). */
export type FaqLink = { kind: FaqLinkKind; label: string; matchedOn: string };

/** One of RBI's FAQ pages. */
export type FaqPage = { externalId: string; title: string; url: string; issuedOn?: string; readOn: string };

/** A question and answer in RBI's own words. Answers keep RBI's breaks: show them with white-space: pre-line. */
export type FaqItem = { id: number; no?: string; section?: string; question: string; answer: string; faq: FaqPage };

export type LinkedFaq = FaqItem & { link: FaqLink };

export type DocumentFaqs = {
  /** Keyed by paragraph number exactly as in the chapters. */
  byParagraph: Record<string, LinkedFaq[]>;
  /** Links to the document as a whole. */
  document: LinkedFaq[];
};

export type FaqDocumentLink = { documentCode: string; documentTitle: string; para?: string; kind: FaqLinkKind; label: string };
export type FaqSearchItem = FaqItem & {
  /** Plain text in which <b>…</b> marks the matched words. */
  snippet?: string;
  links: FaqDocumentLink[];
};
export type FaqSearchResult = { q: string; total: number; limit: number; items: FaqSearchItem[]; pages: (FaqPage & { items: number })[] };

// ---- Phase 3: time and structure. Every field is optional, so an older server's answers still read. ----

/**
 * A defined term a duty or a paragraph uses (E5): the term as RBI defines it, the address of its definition in reader
 * form ("Para 3(1)(xii)", "Ch I, 3(1)(xii)", "Para 3 footnote") and the definition's first 300 characters, in RBI's words.
 */
export type DefinedTermRef = { term: string; address?: string; text: string };

/**
 * A sentence of RBI's that narrows who a duty covers (E7): "This paragraph shall not apply to …". `address`: the clause
 * that says so, in reader form ("Para 5.1 proviso"); `entityTypes`: who it names, as readers see them; `kind`: `only`
 * (covers only those) or `excludes` (covers everyone the document covers but those); `line`: the server's sentence,
 * ready to show ("Who it covers may be narrower: see para 5", "Doesn't cover Base Layer NBFCs, as para 5 says"). Until
 * an editor confirms it, the register still shows everyone the document covers, with a notice that it may be narrower.
 * One an editor turned down is not sent at all.
 */
export type CarveOutKind = 'only' | 'excludes';
export type CarveOut = { address?: string; entityTypes?: string[]; kind?: CarveOutKind | string; confirmed?: boolean; line?: string };

/** Where a retired duty went (E6). `unknown` until the rules or an editor decide. */
export type SuccessorKind = 'carried_into' | 'changed_in' | 'dropped_by_rbi' | 'unknown';
/** As phase3-api.md's `successor`. `line` is the server's own words ("Carried into FRM-021"). */
export type Successor = {
  kind: SuccessorKind | string;
  /** The live duty it went into (carried_into, changed_in only). */
  code?: string; title?: string; documentCode?: string; documentTitle?: string;
  /** The day it stopped applying; absent when unknown. */
  on?: string;
  decidedBy?: 'rules' | 'editor' | string;
  note?: string;
  line?: string;
};

/** GET /api/accuracy (E8, public, cached 10 min, no per-person data). Score and gate parts as on the admin report. */
export type PublicAccuracy = {
  /** The day of the newest hand-check score (India time), else the day the figures were worked out. */
  measuredOn?: string;
  /**
   * The latest hand-check scores, percent 0 to 100 (null: not measured), as the admin report's `latest`.
   * `completeOnly`: the same over documents whose text was read in full. Null before the first run.
   */
  latest?: { ranAt?: string; documentsScored?: number; overall?: PublicScores; completeOnly?: PublicScores } | null;
  /** Errors the blind audit found in editor-accepted lines over 30 days, percent; null when none were audited. */
  auditErrorRate30d?: number | null;
  /** How many lines the blind audit looked at in those 30 days. */
  audited30d?: number;
  /** Live lines by label: { REVIEWED: 1200, AUTO_CHECKED: 300, AI_UNCHECKED: 18000, SECOND_CHECK_PENDING: 40, … }. */
  linesByLabel?: Partial<Record<SourceKind, number>>;
  /** Whether the weekly email can go. No `checks` list: the page works the checks out from `metrics`. */
  gate?: Omit<GateState, 'checks'>;
  /** The numbers behind the weekly email's checks. */
  metrics?: TrustMetrics;
  /** Reader reports this calendar month. `topType`: the most common kind ("date_or_deadline"), with its label. */
  reportsThisMonth?: {
    received?: number; beingChecked?: number; fixed?: number; noChange?: number;
    topType?: ReportType | string | null; topTypeLabel?: string | null;
  };
  /** The hand-checked set was labelled by an AI agent, not a person. */
  labelledByAi?: boolean;
  /** When the server worked these figures out (it keeps them 10 minutes). */
  computedAt?: string;
};
export type PublicScores = Partial<Record<AccuracyMeasure, number | null>>;
