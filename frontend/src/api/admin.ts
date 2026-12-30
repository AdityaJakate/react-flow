import { request } from './client';
import type {
  ApplicabilityFrom, Bearer, CarveOut, ClassifiedBy, DefinedTermRef, DueRule, DutyChecks, DutyFunction, DutyType, GateState, RbiReturn, ReportProgress, ReportType, SourceKind,
  SourceTag, StatusKind, Successor, SuccessorKind,
} from './types';

export type EndKind = 'Withdrawn' | 'Superseded' | 'Repealed';

export type DocumentForm = {
  code: string; type: string; title: string; shortTitle?: string; refNo?: string; issuedOn: string;
  effectiveText?: string;
  /** Free-text status note; the status itself is worked out from the dates. */
  status?: string;
  addressee?: string; line?: string; sourceUrl?: string;
  /** Left blank, the server works it out from the effective wording or the issue date. */
  effectiveOn?: string;
  /** Ignored, with endedOn and endedByCode, when there is no end. */
  endKind?: EndKind; endedOn?: string; endedByCode?: string;
  summary: string[]; todos: string[]; applicability?: unknown; reason?: string; notReason?: string;
  deadlineOn?: string; deadlineWhat?: string; published: boolean;
};
export type DocRow = { code: string; type: string; title: string; issuedOn: string; status?: string; published: boolean; updatedAt?: string };
export type InboxRow = { id: number; feed: string; title: string; link?: string; publishedAt?: string; status: string; documentCode?: string };

export const adminApi = {
  me: () => request<{ signedIn: boolean; username?: string }>('/api/auth/me'),
  login: (username: string, password: string) =>
    request<{ signedIn: boolean; username?: string }>('/api/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) }),
  logout: () => request('/api/auth/logout', { method: 'POST' }),
  documents: () => request<DocRow[]>('/api/admin/documents'),
  document: (code: string) => request<DocumentForm>(`/api/admin/documents/${encodeURIComponent(code)}`),
  create: (f: DocumentForm) => request<DocumentForm>('/api/admin/documents', { method: 'POST', body: JSON.stringify(f) }),
  update: (code: string, f: DocumentForm) =>
    request<DocumentForm>(`/api/admin/documents/${encodeURIComponent(code)}`, { method: 'PUT', body: JSON.stringify(f) }),
  remove: (code: string) => request(`/api/admin/documents/${encodeURIComponent(code)}`, { method: 'DELETE' }),
  /** What links to the document, and what a delete would remove or leave pointing nowhere. */
  dependencies: (code: string) => request<DocumentDependencies>(`/api/admin/documents/${encodeURIComponent(code)}/dependencies`),
  inbox: (status = 'NEW') => request<InboxRow[]>(`/api/admin/inbox?status=${status}`),
  refreshInbox: () => request<Record<string, unknown>>('/api/admin/inbox/refresh', { method: 'POST' }),
  rbiImportStatus: () => request<RbiImportStatus>('/api/admin/import/rbi'),
  startRbiImport: () => request<RbiImportStatus>('/api/admin/import/rbi', { method: 'POST' }),
  /** `days` 0 is all time. `entityType` narrows to visitors of that type; 'none' is visitors who haven't picked one. */
  activity: (days: number, entityType?: string) =>
    request<ActivityReport>(`/api/admin/activity?${new URLSearchParams({ days: String(days), ...(entityType ? { entityType } : {}) })}`),
  activityByEntityType: () => request<EntityTypeActivity>('/api/admin/activity/entity-types'),
  aiStatus: () => request<AiStatus>('/api/admin/ai/simplify'),
  startAi: () => request<AiStatus>('/api/admin/ai/simplify', { method: 'POST' }),
  setInboxStatus: (id: number, status: string, documentCode?: string) =>
    request<InboxRow>(`/api/admin/inbox/${id}/status`, { method: 'POST', body: JSON.stringify({ status, documentCode }) }),
  digest: () => request<DigestAdmin>('/api/admin/digest'),
  reviewQueue: (f: ReviewQueueFilter) => request<ReviewQueuePage>(`/api/admin/review/queue?${queueParams(f)}`),
  reviewItem: (code: string) => request<ReviewItem>(`/api/admin/review/items/${enc(code)}`),
  setReviewed: (code: string, reviewed: boolean) =>
    request<unknown>(`/api/admin/obligations/${enc(code)}/review`, { method: 'POST', body: JSON.stringify({ reviewed }) }),
  /** `rule` null: everyone the document covers. The server checks the rule and says what is wrong with it. */
  setApplicability: (code: string, rule: unknown) =>
    request<ReviewItem>(`/api/admin/obligations/${enc(code)}/applicability`, { method: 'PUT', body: JSON.stringify({ rule }) }),
  reportsFor: (code: string) => request<ReportView[]>(`/api/admin/obligations/${enc(code)}/reports`),
  reports: (f: ReportsFilter) =>
    request<ReportsPage>(`/api/admin/reports?${new URLSearchParams({ status: f.status, page: String(f.page ?? 0), size: String(f.size ?? 50) })}`),
  /** `note` (phase 2, up to 500 characters) is shown to the reader on their tracking page. */
  setReportStatus: (id: number, status: ReportState, note?: string) =>
    request<ReportView>(`/api/admin/reports/${id}`, { method: 'PUT', body: JSON.stringify(note === undefined ? { status } : { status, note }) }),
  /** The reader's contact in full. The server logs who revealed it. */
  revealContact: (id: number) => request<RevealedContact>(`/api/admin/reports/${id}/contact/reveal`, { method: 'POST' }),
  reviewReasons: () => request<ReviewReason[]>('/api/admin/review/reasons'),
  verdict: (code: string, v: VerdictRequest) =>
    request<VerdictResult>(`/api/admin/obligations/${enc(code)}/verdict`, { method: 'POST', body: JSON.stringify(v) }),
  /** A missed duty, written by an editor. */
  addDuty: (documentCode: string, d: NewDuty) =>
    request<VerdictResult>(`/api/admin/documents/${enc(documentCode)}/duties`, { method: 'POST', body: JSON.stringify(d) }),
  history: (code: string) => request<DutyHistory>(`/api/admin/obligations/${enc(code)}/history`),
  secondChecks: (page = 0, size = 20) => request<SecondChecksPage>(`/api/admin/second-checks?page=${page}&size=${size}`),
  auditQueue: (page = 0, size = 20) => request<AuditQueuePage>(`/api/admin/audit-queue?page=${page}&size=${size}`),
  audit: (id: number, v: AuditRequest) => request<AuditResult>(`/api/admin/audit/${id}`, { method: 'POST', body: JSON.stringify(v) }),
  reviewStats: () => request<ReviewStats>('/api/admin/review-stats'),
  batchAcceptable: (documentCode: string) => request<BatchAcceptable>(`/api/admin/documents/${enc(documentCode)}/batch-accept`),
  batchAccept: (documentCode: string, codes: string[]) =>
    request<BatchAcceptResult>(`/api/admin/documents/${enc(documentCode)}/batch-accept`, { method: 'POST', body: JSON.stringify({ codes }) }),
  /** The scanner's duty sentences for a document (C2). `state` "open": those still waiting for a decision. */
  dutySentences: (documentCode: string, state?: 'open') =>
    request<DutySentencesPage>(`/api/admin/documents/${enc(documentCode)}/duty-sentences${state ? `?state=${state}` : ''}`),
  setDisposition: (documentCode: string, id: number, d: DispositionRequest) =>
    request<DutySentence>(`/api/admin/documents/${enc(documentCode)}/duty-sentences/${id}/disposition`, { method: 'POST', body: JSON.stringify(d) }),
  /** Sets when a return is due from RBI's wording; the server reads it with the duties' parser and says what it can't. */
  setReturnDue: (id: number, due: ReturnDueRequest) =>
    request<RbiReturn>(`/api/admin/returns/${id}/due`, { method: 'PUT', body: JSON.stringify(due) }),
  clearReturnDue: (id: number) => request<void>(`/api/admin/returns/${id}/due`, { method: 'DELETE' }),
  jobs: () => request<JobList>('/api/admin/jobs'),
  /** Starts a run in the background and returns the job as it is now. A 409 means it is already running or can't run here. */
  runJob: (id: string) => request<Job>(`/api/admin/jobs/${encodeURIComponent(id)}/run`, { method: 'POST' }),
  /** The pipeline, the parsing rules and the known limits, as the server's own code describes them. */
  howItWorks: () => request<HowItWorks>('/api/admin/how-it-works'),
  /**
   * Phase 3 (E7): an editor confirms that RBI's sentence narrows who the duty covers ("confirm"), or says it doesn't
   * ("reject", with a note). Either way a review row records it. 404 on an older server.
   */
  decideCarveOut: (code: string, d: CarveOutDecision) =>
    request<ReviewItem | undefined>(`/api/admin/obligations/${enc(code)}/carve-out`, { method: 'POST', body: JSON.stringify(d) }),
  /** Phase 3 (E4): how each amendment's operations were applied to its parent's text. */
  amendments: (status: AmendmentStatusFilter = 'all', amendment?: string) =>
    request<AmendmentsPage>(`/api/admin/amendments?${new URLSearchParams({ status, ...(amendment ? { amendment } : {}) })}`),
  /** Retry every operation of the amendment that isn't applied or applied by hand. */
  applyAmendment: (code: string) => request<AmendmentRunResult>(`/api/admin/amendments/${enc(code)}/apply`, { method: 'POST' }),
  /** An editor applied these operations (or every failed and pending one) by hand. `note` is required. */
  markAmendmentManual: (code: string, note: string, ids?: number[]) =>
    request<AmendmentRunResult>(`/api/admin/amendments/${enc(code)}/mark-manual`, { method: 'POST', body: JSON.stringify(ids ? { note, ids } : { note }) }),
  /** Phase 3 (E6): retired duties and where they went; `state` unknown by default. */
  successors: (state: SuccessorState = 'unknown', page = 0, size = 50) =>
    request<SuccessorsPage>(`/api/admin/successors?state=${state}&page=${page}&size=${size}`),
  setSuccessor: (code: string, d: SuccessorDecision) =>
    request<SuccessorItem>(`/api/admin/successors/${enc(code)}`, { method: 'POST', body: JSON.stringify(d) }),
  /** The latest hand-check scores and the trust gate. */
  accuracy: () => request<AccuracyReport>('/api/admin/accuracy'),
  /** Starts a hand-check score run (the "golden-score" job) and returns the report as it is now. */
  scoreAccuracy: () => request<AccuracyReport>('/api/admin/accuracy', { method: 'POST' }),
  /** The document's AI runs, newest first. */
  aiRuns: (code: string) => request<AiRun[]>(`/api/admin/documents/${enc(code)}/ai-runs`),
  /** A shadow run's answers against the live register. */
  candidates: (code: string) => request<CandidatesDiff>(`/api/admin/documents/${enc(code)}/candidates`),
  promoteCandidates: (code: string) =>
    request<CandidatesResult>(`/api/admin/documents/${enc(code)}/candidates/promote`, { method: 'POST' }),
  discardCandidates: (code: string) =>
    request<CandidatesResult>(`/api/admin/documents/${enc(code)}/candidates/discard`, { method: 'POST' }),
};

/** The hand-check measures, as percentages (0 to 100, one decimal). null or absent: not measured (nothing to count). */
/**
 * `citationAccuracy` is at paragraph level; `clauseAccuracy` (phase 3, E1) counts only pairs whose hand-checked duty
 * names a clause, and is null until the register's quotes carry clauses.
 */
export type AccuracyMeasure = 'recall' | 'precision' | 'citationAccuracy' | 'clauseAccuracy' | 'spanExact' | 'meaningKept' | 'dueAgreement';
export type AccuracyScores = Partial<Record<AccuracyMeasure, number | null>>;

/** One hand-checked document's scores. */
export type AccuracyDocument = {
  code: string; title?: string;
  /** Duties in the hand-check file, live duties in the register, and pairs matched. */
  goldDuties?: number; storedDuties?: number; matched?: number;
  /** false: the hand-check file says part of RBI's text could not be read. */
  complete?: boolean;
  scores: AccuracyScores;
};

/** One score run, kept in golden_run. */
export type AccuracyRun = {
  ranAt: string;
  overall: AccuracyScores;
  documents: AccuracyDocument[];
  /** The distinct labelledBy values of the hand-check files scored, e.g. "Compliance expert agent (AI), not a person". */
  labelledBy?: string[];
};

/** The register's trust numbers (GET /api/admin/trust), with the phase 1 additions. Every field may be missing. */
export type TrustMetrics = {
  liveObligations?: number; liveFromNotLiveDocuments?: number; quotesShownNotVerified?: number;
  quotesNotInText?: string[]; undatedPercent?: number; undatedTargetPercent?: number; undatedOnTarget?: boolean;
  ambiguousCitations?: number; hiddenQuotesAwaitingReanchor?: number; documentsCapHit?: number;
  documentsCapHitCodes?: string[]; autoCheckedLive?: number;
  /**
   * Phase 2 (C2): documents with a duty sentence that no duty or reason settles yet ("extraction incomplete"), up to 50
   * of their codes, and how many such sentences there are. Their presence also says the cap hit is a gate condition.
   */
  documentsIncomplete?: number; documentsIncompleteCodes?: string[]; openDutySentences?: number;
};

/** GET and POST /api/admin/accuracy. */
export type AccuracyReport = {
  /** Absent or null before the first run. */
  latest?: AccuracyRun | null;
  /** A score run is going on now: the page reads again every few seconds until it ends. */
  running?: boolean;
  /** The trust gate, with its checks when the server lists them. */
  gate?: GateState;
  /** The trust numbers, for servers that send no `gate.checks`. */
  metrics?: TrustMetrics;
  /** How many hand-check files the server loaded. */
  goldenFiles?: number;
  /** true when any hand-check file says it was labelled by AI. Older answers may only send `latest.labelledBy`. */
  labelledByAi?: boolean;
  /** The last run's error, when it failed. */
  error?: string;
};

/** One AI run on a document (table ai_run). */
export type AiRun = {
  id: number;
  /** The job that ran it, such as "ai-simplify". */
  job?: string;
  provider?: string; model?: string; promptVersion?: string; inputSha?: string;
  startedAt: string; finishedAt?: string;
  /** "Done", "Unchanged", "Failed", "Stopped early"… as the server words it. */
  outcome?: string;
  inputTokens?: number; outputTokens?: number;
  dutiesReturned?: number; dutiesKept?: number;
  /** Why duties were dropped, with how many each: { "ambiguous citation": 2 }. */
  dutiesDroppedReasons?: Record<string, number>;
  /** The answers went to shadow candidates, not the register. */
  shadow?: boolean;
  /** Why the run stopped early, e.g. "monthly AI budget reached". */
  stoppedEarly?: string;
  /** Why the run failed, when it did. */
  error?: string;
  /** What an editor did with a shadow run, and when. */
  promotedAt?: string; promotedBy?: string; discardedAt?: string; discardedBy?: string;
  /**
   * Phase 2 (C1): a long document is read one chapter per call. Each call is its own row, with job
   * "ai-simplify-chapter", the part's label (`chunk`) and the document run it belongs to (`parentRunId`).
   */
  chunk?: string | null; parentRunId?: number | null;
  /** The reading (or this chapter's call) hit the limit of 25 duties, so it may have more. */
  capHit?: boolean;
};

/** A duty as a shadow run wrote it, or as the register holds it. */
export type CandidateDuty = {
  /** The register's code (live duties and matched candidates). */
  code?: string;
  title: string; plain?: string; para?: string; address?: string; quote?: string; dueText?: string; dutyType?: DutyType;
};
/** A live duty the shadow run would change. Field keys as on register changes: title, plain, quote, para, due… */
export type CandidateChange = { code: string; live: CandidateDuty; candidate: CandidateDuty; fields?: Record<string, { old?: string; new?: string }> };
/** GET .../candidates: empty lists when no shadow run is waiting. */
export type CandidatesDiff = {
  /** The waiting shadow run; absent when none is waiting. A waiting run may match the register exactly (empty lists). */
  aiRunId?: number; ranAt?: string; provider?: string; model?: string; promptVersion?: string;
  added: CandidateDuty[]; changed: CandidateChange[]; removed: CandidateDuty[];
};
/** POST .../candidates/promote and .../discard: what was done. */
export type CandidatesResult = { aiRunId?: number; added?: number; changed?: number; removed?: number; discarded?: number };

// ---- Phase 3 (E4): amendments applied to the parent's text, as phase3-api.md ----

export type AmendmentOpKind = 'substitute_words' | 'insert_words' | 'delete_words' | 'substitute_part' | 'insert_paragraph'
  | 'insert_part' | 'delete_part' | 'unread';
export type AmendmentOperation = {
  kind: AmendmentOpKind | string; target?: string | null; part?: string | null;
  oldWords?: string | null; newWords?: string | null; newNo?: string | null; newText?: string | null;
  before?: boolean; sentence?: string | null;
};
export type AmendmentStatus = 'applied' | 'failed' | 'pending' | 'manual';
export type AmendmentStatusFilter = AmendmentStatus | 'all';
/** One operation of one amendment and what became of it. `words`: the server's plain sentence for it. */
export type AmendmentItem = {
  /** `parentCode` is absent when no parent could be told (the reason says why). */
  id: number; amendmentCode: string; amendmentTitle?: string; parentCode?: string; parentTitle?: string;
  index?: number; kind?: AmendmentOpKind | string; words?: string; operation?: AmendmentOperation; sentence?: string;
  status: AmendmentStatus | string; reason?: string; effectiveOn?: string;
  appliedAt?: string; decidedBy?: string; note?: string; versionsWritten?: number; updatedAt?: string;
};
export type AmendmentsPage = { items: AmendmentItem[]; counts?: Partial<Record<AmendmentStatus, number>> };
export type AmendmentRunResult = {
  amendmentCode: string; applied?: number; failed?: number; pending?: number; manual?: number; message?: string; items?: AmendmentItem[];
};

// ---- Phase 3 (E6): successors of retired duties ----

export type SuccessorState = 'unknown' | 'all' | 'rules' | 'editor' | 'carried_into' | 'changed_in' | 'dropped_by_rbi';
export type SuccessorCandidate = { code: string; title: string; documentCode?: string; documentTitle?: string; score?: number };
export type SuccessorItem = {
  code: string; title: string; documentCode: string; documentTitle?: string; para?: string; quote?: string;
  cause?: 'document_ended' | 'paragraph_deleted' | string; endKind?: string;
  successor?: Successor | null; decidedAt?: string; actor?: string;
  candidates?: SuccessorCandidate[];
};
export type SuccessorsPage = { items: SuccessorItem[]; page: number; size: number; total: number; counts?: Record<string, number> };
export type SuccessorDecision = { kind: SuccessorKind; successorCode?: string; note?: string };

export type CarveOutDecision = { decision: 'confirm' | 'reject'; note?: string };

export type ReturnDueRequest = { dueText: string; documentCode: string; para: string };

const enc = encodeURIComponent;

export type ReviewState = 'unchecked' | 'reviewed';
export type ReviewQueueFilter = {
  state?: ReviewState; entityType?: string; document?: string;
  /** Phase 2: 'document' lists one document's duties in register order with a progress count (needs `document`). */
  mode?: 'document';
  /** Phase 2: 'risk' (the server's default for To check) or 'register'. */
  order?: 'risk' | 'register';
  /** Only duties with at least one report, new or done. The server filters, so `total` counts these only. */
  withReports?: boolean;
  page?: number; size?: number;
};

/** The queue's query string; empty filters are left out. */
export function queueParams(f: ReviewQueueFilter): string {
  const p = new URLSearchParams({ state: f.state ?? 'unchecked', page: String(f.page ?? 0), size: String(f.size ?? 20) });
  if (f.entityType) p.set('entityType', f.entityType);
  if (f.document) p.set('document', f.document);
  if (f.withReports) p.set('withReports', 'true');
  if (f.mode && f.document) p.set('mode', f.mode);
  if (f.order) p.set('order', f.order);
  return p.toString();
}

/** A duty as the review screen sees it: the AI's work, RBI's stored paragraphs beside it, and its reports. */
export type ReviewItem = {
  code: string; documentCode: string; documentTitle: string; para?: string; title: string;
  /** "ai" or "editor". */
  source?: string;
  reviewState: ReviewState; reviewedBy?: string; reviewedAt?: string;
  quoteVerified: boolean; dueKind?: string;
  dutyType?: DutyType; functions: DutyFunction[]; classifiedBy?: ClassifiedBy; penalisedTheme: boolean;
  plain?: string; steps: string[];
  /** The AI's quote, shown to editors even when it isn't matched to RBI's text; `quoteVerified` says which. */
  storedQuote?: string;
  due?: DueRule; dueText: string;
  applicability?: unknown; applicabilityFrom: ApplicabilityFrom; documentApplicability?: unknown;
  documentSourceUrl?: string; documentStatusKind: StatusKind;
  /** RBI's stored text of the cited paragraphs; empty when not stored. */
  /**
   * RBI's stored text of the cited paragraphs, the quoted one first. `address`: its label as `quotePara` writes it
   * ("IV/2", "5.1", "Intro"); older servers leave it out.
   */
  paragraphs: { no: string; chapter?: string; text: string; address?: string }[];
  textStored: boolean;
  reportsNew: number; reportsTotal: number;
  /**
   * The register's label for it, AUTO_CHECKED included. The server sends the kind alone ("AUTO_CHECKED"); an object is
   * read too. Older servers leave it out and the page works it out.
   */
  sourceTag?: SourceKind | SourceTag;
  /** The clause the duty cites, in full: "Ch IV, 2(1)(b)". Older servers leave it out. */
  address?: string;
  /** The rule-based checks. Older servers leave it out. */
  checks?: DutyChecks;
  /** The exact quoted sentence (with its proviso): the part of `storedQuote` at the offsets. */
  quoteSentence?: string;
  /** Where the quote is: offsets into the text of the paragraph whose `address` is `quotePara` (see `quoteAnchor`). */
  quoteStart?: number; quoteEnd?: number; quotePara?: string;
  /**
   * What the offsets count in: 'paragraph' (RBI's stored text of `quotePara`, the default) or 'stored_quote' (the stored
   * quote itself, when RBI's text isn't stored and the quote is a whole paragraph).
   */
  quoteAnchor?: 'paragraph' | 'stored_quote';
  // Phase 2 (C5 to C9). Every field may be missing on an older server.
  /** Fingerprints of the RBI text and of the AI line the screen shows; the verdict sends `aiLineSha` back. */
  textSha?: string; aiLineSha?: string;
  /** Fields an editor changed: a later AI reading never overwrites them. */
  lockedFields?: LockedField[];
  secondCheck?: SecondCheck;
  highRisk?: boolean;
  riskReasons?: RiskReason[];
  riskGroup?: 'reports' | 'high_risk' | 'failed_checks' | 'rest';
  /** The AI checker's latest answer on this duty and its sentence (C9). Never a label. */
  aiCheck?: AiCheck;
  retiredAt?: string; retiredReason?: 'rejected' | 'split' | 'merged'; replacedBy?: string[];
  /**
   * Phase 3 adds rbi_text_changed (E3: a new import changed the cited text), amendment_applied (E4: an amendment did)
   * and definition_changed (E5: a term's definition changed).
   */
  reopenedReason?: 'second_check_failed' | 'audit_failed' | 'batch_reopened' | 'rbi_text_changed' | 'amendment_applied' | 'definition_changed' | string;
  /** Who must do it (C3, a later server). Missing: the entity. */
  bearer?: Bearer;
  /** Phase 3 (E5): the defined terms it depends on. */
  terms?: DefinedTermRef[];
  /** Phase 3 (E1): the clause of the quoted paragraph its quote sits in, with offsets into that paragraph's text. */
  clause?: { label: string; start?: number; end?: number };
  /** Phase 3 (E7): a sentence of RBI's that may narrow who it covers, waiting for an editor or confirmed. */
  carveOut?: CarveOut | null;
  /** Phase 3 (E6): where it went, once retired. */
  successor?: Successor | null;
};
/** One document's progress in document mode: `left` still to check, `done` checked (pending second checks included). */
export type ReviewProgress = { document: string; total: number; left: number; done: number; pendingSecondCheck?: number };
export type ReviewQueuePage = { items: ReviewItem[]; page: number; size: number; total: number; progress?: ReviewProgress };

export type LockedField = 'title' | 'plain' | 'due' | 'para' | 'address' | 'dutyType' | 'functions' | 'bearer';
export type SecondCheck = {
  state: 'pending';
  reason?: 'edit' | 'reject' | 'high_risk_accept' | 'high_risk_edit' | 'high_risk_add' | string;
  /** Who made the change that waits; hidden in the blind audit. */
  by?: string; at?: string;
};
export type RiskReason = { code: string; label: string };
export type AiCheckVerdict = 'supports' | 'partly' | 'does_not_support';
export type AiCheck = { verdict: AiCheckVerdict; reason?: string; model?: string; promptVersion?: string; at?: string };

/** Why an editor edited, split, merged or rejected a line (GET /api/admin/review/reasons, or the list built in). */
export type ReasonCode = 'condition_left_out' | 'wrong_date_or_number' | 'wrong_paragraph' | 'not_entity_duty' | 'withdrawn_rule'
  | 'two_duties_in_one' | 'wording_unclear' | 'other';
export type ReviewReason = { code: ReasonCode | string; label: string; needsNote?: boolean };

export type Verdict = 'accept' | 'edit' | 'reject' | 'split' | 'merge' | 'take_back' | 'second_check_pass' | 'second_check_fail';
/** The fields an edit may change. `functions` alone keeps the type. */
export type DutyChanges = Partial<{ title: string; plain: string; dueText: string; para: string; address: string; dutyType: DutyType; functions: DutyFunction[]; bearer: Bearer }>;
export type SplitDuty = { title: string; plain?: string; dueText?: string; para?: string; quote?: string; dutyType?: DutyType; functions?: DutyFunction[] };
export type VerdictRequest = {
  verdict: Verdict; reasonCode?: string; note?: string; aiLineSha?: string;
  changes?: DutyChanges; splitInto?: SplitDuty[]; mergeWith?: string[];
};
export type VerdictResult = {
  code: string; verdict: Verdict | 'add'; reviewId?: number;
  created: string[]; retired: string[];
  secondCheck?: 'pending' | null;
  /** One plain sentence for a toast. */
  message?: string;
  item?: ReviewItem;
};
export type NewDuty = SplitDuty & { para: string; reasonCode?: string | null; note?: string | null };

/** One row of a duty's review record, newest first. */
export type HistoryRow = {
  id: number; verdict: Verdict | 'add' | string; reasonCode?: string; reasonLabel?: string; note?: string;
  actor?: string; at: string; textSha?: string; aiLineSha?: string;
  changes?: Record<string, { before?: unknown; after?: unknown }>;
  relatedCodes?: string[]; batchId?: string | null;
};
export type DutyHistory = {
  code: string; lockedFields?: LockedField[]; secondCheck?: SecondCheck;
  retiredReason?: 'rejected' | 'split' | 'merged' | null; replacedBy?: string[];
  items: HistoryRow[]; aiChecks?: AiCheck[];
};

/** Lines another editor made that wait for your second check. Your own are counted, not listed. */
export type SecondChecksPage = { items: ReviewItem[]; page: number; size: number; total: number; yours?: number; editors?: number; note?: string | null };
export type AuditItem = { id: number; sampleKind: 'accepted' | 'high_risk' | 'batch' | string; sampledAt?: string; duty: ReviewItem };
export type AuditQueuePage = { items: AuditItem[]; page: number; size: number; total: number; hiddenYours?: number; editors?: number; note?: string | null };
export type AuditRequest = { verdict: 'pass' | 'fail'; reasonCode?: string; note?: string };
export type AuditResult = { id: number; code: string; verdict: 'pass' | 'fail'; reopened: string[]; batchReopened: boolean; message?: string };

export type DutyTypeStats = {
  dutyType: DutyType | 'unsorted' | string; accepted: number; audited: number; auditErrors: number; errorRate: number | null;
  audited30: number; errors30: number; errorRate30: number | null; mode: 'full' | 'sample'; pendingSecondChecks: number; why?: string;
};
export type ReviewStats = {
  editors: number; types: DutyTypeStats[];
  batch: { enabled: boolean; batchesAccepted: number; audited30: number; errors30: number; errorRate30: number | null; reason?: string | null };
  openAudits: number;
  rules: { auditPercent: number; highRiskAuditPercent: number; batchAuditPercent: number; sampleAfterAudited: number;
           maxErrorRatePercent: number; batchMaxErrorRatePercent: number };
};

export type BatchAcceptable = { enabled: boolean; reason?: string | null; eligible: string[]; max: number; note?: string };
export type BatchAcceptResult = { batchId: string; accepted: string[]; sampledForAudit: number; message?: string };

/**
 * A sentence with duty words (shall, must, should…) that the scanner found in RBI's text (C2), and what an editor
 * decided: open, added (a new duty), covered (by another duty) or no_duty (with a reason).
 */
export type Disposition = 'open' | 'added' | 'covered' | 'no_duty';
export type DutySentence = {
  id: number;
  /** The paragraph's label, as a citation names it ("V/4"); `address` is how readers see it ("Ch V, 4"). */
  para?: string; address?: string;
  /** Where the offsets point: the paragraph's stored text, or a duty's stored quote when the text isn't stored. */
  source?: 'paragraph' | 'stored_quote' | string;
  start?: number; end?: number; sentence: string; disposition: Disposition;
  obligationCode?: string; reasonCode?: string; reasonLabel?: string; note?: string;
  /** Who the sentence's subject is (C3). Not the entity: never counted as missed. */
  bearer?: Bearer; bearerLabel?: string;
  decidedBy?: string; decidedAt?: string;
};
/**
 * GET .../duty-sentences. `total`: the entity's duty sentences; `matched`: those settled (covered, added or no duty);
 * `notEntity`: sentences set aside as another bearer's; `incomplete`: any sentence is still open. A bare list is read too.
 */
export type DutySentencesPage = {
  document?: string; items: DutySentence[]; matched?: number; total?: number; notEntity?: number; incomplete?: boolean;
  counts?: Record<string, number>;
};
/**
 * POST .../disposition. "added" with `obligationCode` points at a duty already added; without it the server adds the
 * duty itself (`title` at least), with the sentence as its exact quote and its paragraph as the citation, in one step.
 */
export type DispositionRequest = {
  disposition: Exclude<Disposition, 'open'>; obligationCode?: string; reasonCode?: string; note?: string;
  title?: string; plain?: string; dueText?: string; dutyType?: DutyType; functions?: DutyFunction[];
};

/** The Reports tab's views: open reports ("new": received or being checked), closed ones ("done"), or all. */
export type ReportStatus = 'new' | 'done';
/** A report's own status: received, being_checked, fixed or no_change; older servers send new or done. */
export type ReportState = ReportProgress | ReportStatus;
export type ReportsFilter = { status: ReportStatus | 'all'; page?: number; size?: number };

/** A reader's report as the Reports tab and the review screen list it, with the duty's document. Titles are null when the duty is gone. */
export type ReportView = {
  id: number; obligationCode: string; obligationTitle?: string | null;
  documentCode?: string | null; documentTitle?: string | null;
  /** The duty is reviewed, so the review screen opens it under Reviewed. */
  reviewed?: boolean;
  message: string;
  createdAt: string; status: ReportState;
  /** Phase 2: what the reader picked, the server's labels, the note the reader sees, and when it last changed or closed. */
  type?: ReportType; typeLabel?: string; statusLabel?: string; statusNote?: string | null;
  statusChangedAt?: string | null; closedAt?: string | null;
  /** Phase 2 (C11): the contact is kept apart and shown masked ("a***@gmail.com"); Reveal reads it (and is logged). */
  hasContact?: boolean; contactMasked?: string | null; contactDeleteAfter?: string | null;
  /** Older servers only: the reader's email or phone itself; null when they left it empty. */
  contact?: string | null;
};
/** `new` and `done` always; the four statuses from phase 2 servers. */
export type ReportCounts = { new: number; done: number; received?: number; beingChecked?: number; fixed?: number; noChange?: number };
export type ReportsPage = { items: ReportView[]; page: number; size: number; total: number; counts: ReportCounts };
/** POST /api/admin/reports/{id}/contact/reveal. */
export type RevealedContact = { contact: string; deleteAfter?: string | null };

/** A plain count of one kind of row, such as { key: 'duties', label: 'duties', count: 45 }. Only non-zero counts are sent. */
export type DependencyCount = { key: string; label: string; count: number };
export type DocRef = { code: string; title: string };
export type DocumentLinkRef = DocRef & { relation: string; direction: 'out' | 'in'; type: string };
export type DocumentDependencies = DocRef & {
  links: DocumentLinkRef[];
  endedBy: DocRef | null; ends: DocRef[];
  /** What a delete removes along with the document. */
  removedWithIt: DependencyCount[];
  /** Rows a delete keeps, but that then point to no document. */
  unlinked: DependencyCount[];
  /** Rows a delete keeps as they are, such as click totals. */
  keptCounts: DependencyCount[];
};

/**
 * Who or what does a step: a scheduled job, a timer outside the jobs (a morning backfill, the weekly email), an editor,
 * or readers.
 */
export type StepKind = 'job' | 'timer' | 'person' | 'readers';

/** One step from RBI's site to readers. Job steps carry their schedule and runs; the rest are people's steps. */
export type FlowStep = {
  id: string; name: string; kind: StepKind; what: string; when: string;
  cron?: string | null; scheduled: boolean; available: boolean; unavailableReason?: string | null;
  nextRunAt?: string | null;
  /** The last finished run since the server started. A step that isn't a job (the weekly email) may give no trigger. */
  lastRun?: (Omit<JobRun, 'trigger'> & { trigger?: JobRun['trigger'] | null }) | null;
  /** The Scheduled jobs card for this step; null for a step no job runs. */
  jobId?: string | null;
  inputs: string[]; outputs: string[];
};
export type ParserPart = { id: string; name: string; usedBy: string; rules: string[]; limits: string[] };
export type HowItWorks = { steps: FlowStep[]; parsers: ParserPart[]; limits: string[] };

export type DigestAdmin = {
  available: boolean; mailConfigured: boolean; enabled: boolean;
  missing: string[];
  cron: string; zone: string;
  counts: { pending: number; active: number; unsubscribed: number };
  lastRun?: {
    ranAt: string; outcome: 'sent' | 'gate_unmet' | 'off'; reason?: string;
    sent: number; nothingNew: number; failed: number; pendingDeleted: number; unsubscribedDeleted: number;
  };
  gate: GateState;
};

export interface RbiImportStatus {
  running: boolean; enabled: boolean; started?: boolean;
  documents: Record<string, number>;
  nextNotificationId: number;
  lastRun: Record<string, unknown>;
}

/** Totals only: the API doesn't store who clicked. */
export type DocumentClicks = { documentCode: string; title: string; type?: string; people: number; opens: number; rbiClicks: number };
export type TabClicks = { tab: string; clicks: number };
export type ActivityReport = { documents: DocumentClicks[]; tabs: TabClicks[] };

/** One entity type's totals, each list in the order of `periods`. `entityType` null: visitors who haven't picked one. */
export type EntityTypeClicks = { entityType: string | null; name: string; people: number[]; opens: number[]; rbiClicks: number[] };
/** `periods` are days, 0 being all time. */
export type EntityTypeActivity = { periods: number[]; rows: EntityTypeClicks[] };

export interface AiStatus {
  running: boolean; enabled: boolean; keySet: boolean; provider: string; model: string; started?: boolean;
  /** Why the AI step is off, in one sentence. */
  problem?: string;
  documents: Record<string, number>;
  lastRun: { outcomes?: Record<string, number>; inputTokens?: number; outputTokens?: number; finishedAt?: string; error?: string };
}

export type RunTrigger = 'SCHEDULE' | 'MANUAL' | 'STARTUP';
export type RunOutcome = 'SUCCEEDED' | 'FAILED' | 'SKIPPED';

/** One run of a job. The server keeps these in memory only, so the list starts again when it restarts. */
export interface JobRun {
  trigger: RunTrigger; triggeredBy?: string;
  startedAt: string; finishedAt?: string;
  outcome?: RunOutcome; summary?: string; error?: string;
}

export interface Job {
  id: string; name: string; description: string;
  cron: string; scheduleText: string;
  /** Only when this job's schedule is on. */
  nextRunAt?: string;
  scheduled: boolean;
  available: boolean; unavailableReason?: string;
  costsCredits: boolean;
  running: boolean; currentRun?: JobRun;
  /** Newest first, at most 10. */
  runs: JobRun[];
}

export interface JobList { scheduledRunsOn: boolean; jobs: Job[] }
