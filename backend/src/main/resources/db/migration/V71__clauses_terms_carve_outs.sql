-- Phase 3, E1 / E5 / E7: clauses, defined terms and per-duty carve-outs. Every change below is either a new table or a
-- nullable column (instant on PostgreSQL, whatever the row count), and the check constraints are each replaced in one
-- statement, as V70 does.

-- E1 Clause addresses: the clause of the quoted paragraph a duty's quote sits in, as RBI prints its label ("(1)(b)",
-- "proviso", "Explanation 1"), with its offsets into the same stored text as quote_start / quote_end. Null until the
-- quote is placed again (Simplify with AI, the re-anchor job, an editor's citation).
alter table obligation add column clause_label varchar(60), add column clause_start int, add column clause_end int;

-- E5 Defined terms: what the Preliminary chapter (or a definitions paragraph, or a footnote) defines. address: where, as
-- readers see it ("Ch I, 3(1)(iv)"); body: the definition's own words as RBI prints them; body_sha: SHA-256 of body, so
-- a change to one definition reopens only the duties that use that term.
create table defined_term (
  id          bigserial    primary key,
  document_id bigint       not null references document(id) on delete cascade,
  term        varchar(200) not null,
  address     varchar(80),
  para        varchar(60),
  clause      varchar(60),
  body        text         not null,
  body_sha    varchar(64)  not null,
  source      varchar(10)  not null default 'paragraph' check (source in ('paragraph', 'footnote')),
  found_at    timestamptz  not null default now(),
  changed_at  timestamptz  not null default now()
);
create unique index defined_term_document_term_idx on defined_term (document_id, term);

-- Which terms each duty uses: a whole-word match in its quote or plain line.
create table obligation_term (
  obligation_code varchar(60) not null references obligation(code) on delete cascade,
  defined_term_id bigint      not null references defined_term(id) on delete cascade,
  primary key (obligation_code, defined_term_id)
);
create index obligation_term_term_idx on obligation_term (defined_term_id);

-- E7 Per-duty carve-outs: a sentence of RBI's text ("This paragraph shall not apply to ...", "The provisions of paragraph
-- X shall apply only to ...", "Notwithstanding ..., Upper Layer NBFCs shall ...") that narrows who one duty covers. It
-- changes the duty's applicability only once an editor confirms it (state confirmed, applicability_from 'carve_out');
-- until then the register shows a notice. kind: 'only' (covers only those named) or 'excludes' (all but those named).
-- names: the entities as readers see them; rule: the applicability rule for those named.
create table obligation_carve_out (
  obligation_code varchar(60)  primary key references obligation(code) on delete cascade,
  document_id     bigint       not null references document(id) on delete cascade,
  kind            varchar(10)  not null check (kind in ('only', 'excludes')),
  address         varchar(80)  not null,
  sentence        text         not null,
  sentence_sha    varchar(64)  not null,
  names           jsonb        not null default '[]'::jsonb,
  rule            jsonb        not null,
  state           varchar(10)  not null default 'proposed' check (state in ('proposed', 'confirmed', 'rejected')),
  decided_by      varchar(100),
  decided_at      timestamptz,
  note            text,
  -- At confirm: the rule the duty had before (an editor's, or its document's), so that a carve-out that is turned down
  -- or that RBI removes gives the duty back exactly what it had; base_from 'editor' or 'inherited'.
  base_rule       jsonb,
  base_from       varchar(10)  check (base_from in ('editor', 'inherited')),
  found_at        timestamptz  not null default now()
);
create index obligation_carve_out_document_idx on obligation_carve_out (document_id);

alter table obligation drop constraint if exists obligation_applicability_from_check,
  add constraint obligation_applicability_from_check check (applicability_from in ('inherited', 'editor', 'carve_out'));
alter table obligation drop constraint if exists obligation_reopened_reason_check,
  add constraint obligation_reopened_reason_check
  check (reopened_reason in ('second_check_failed', 'audit_failed', 'batch_reopened', 'rbi_text_changed', 'amendment_applied',
                             'definition_changed'));
alter table obligation_review drop constraint if exists obligation_review_verdict_check,
  add constraint obligation_review_verdict_check
  check (verdict in ('accept', 'edit', 'reject', 'split', 'merge', 'add', 'take_back', 'second_check_pass', 'second_check_fail',
                     'reopen', 'carve_out_confirm', 'carve_out_reject'));
alter table obligation_review drop constraint if exists obligation_review_reason_code_check,
  add constraint obligation_review_reason_code_check
  check (reason_code in ('condition_left_out', 'wrong_date_or_number', 'wrong_paragraph', 'not_entity_duty', 'withdrawn_rule',
                         'two_duties_in_one', 'wording_unclear', 'other', 'rbi_text_changed', 'amendment_applied',
                         'definition_changed'));
