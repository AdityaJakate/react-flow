-- Phase 1, B7 + B8: one row per AI reading of a document, and the duties a shadow reading found.

-- Every time the simplify job reads (or decides not to read) a document. input_sha is the SHA-256 (hex) of the
-- document text exactly as the model is sent it; a document whose input_sha and prompt_version equal its last Done
-- live reading is not sent again (outcome 'Unchanged'). Tokens add up to the monthly AI budget.
create table ai_run (
  id                      bigserial primary key,
  document_id             bigint not null references document(id) on delete cascade,
  job                     varchar(40)  not null,
  provider                varchar(40),
  model                   varchar(60),
  prompt_version          varchar(20)  not null,
  input_sha               varchar(64),
  started_at              timestamptz  not null,
  finished_at             timestamptz,
  outcome                 varchar(40)  not null,
  input_tokens            bigint       not null default 0,
  output_tokens           bigint       not null default 0,
  duties_returned         integer,
  duties_kept             integer,
  duties_dropped_reasons  jsonb        not null default '{}'::jsonb,
  -- Why the run stopped before this document, e.g. 'monthly AI budget reached'.
  stopped_early           varchar(200),
  error                   varchar(300),
  -- A shadow reading: its duties went to obligation_candidate, not the register. answer keeps the AI's whole reading
  -- so that promoting it applies exactly what was shown. promoted_at / discarded_at say what an editor did with it.
  shadow                  boolean      not null default false,
  answer                  jsonb,
  promoted_at             timestamptz,
  promoted_by             varchar(100),
  discarded_at            timestamptz,
  discarded_by            varchar(100)
);
create index ai_run_document_idx on ai_run (document_id, started_at desc);
create index ai_run_started_idx on ai_run (started_at);

-- A duty as a shadow reading would store it: the shape of obligation's AI fields, plus the run it came from.
create table obligation_candidate (
  id                bigserial primary key,
  ai_run_id         bigint not null references ai_run(id) on delete cascade,
  document_id       bigint not null references document(id) on delete cascade,
  position          integer not null,
  title             varchar(400) not null,
  plain             text,
  para              varchar(60) not null,
  quote             text,
  due_text          text,
  duty_type         varchar(30),
  functions         jsonb not null default '[]'::jsonb,
  address           varchar(80),
  quote_start       integer,
  quote_end         integer,
  quote_para        varchar(60),
  quote_source_sha  varchar(64),
  quote_anchor      varchar(20) check (quote_anchor in ('paragraph', 'stored_quote')),
  created_at        timestamptz not null default now()
);
create index obligation_candidate_document_idx on obligation_candidate (document_id, ai_run_id);
