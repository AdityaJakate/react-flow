-- Phase 3, E6: where a duty went when it stopped applying (its document was withdrawn, superseded or repealed, or an
-- amendment deleted its paragraph). kind: carried_into (the same RBI words in a live duty of the successor document),
-- changed_in (said with changes there), dropped_by_rbi (no successor), unknown (an editor decides).
-- decided_by: rules (worked out again on each run until an editor answers) or editor (never changed by the rules).
create table obligation_successor (
  retired_code       varchar(60) primary key references obligation(code) on delete cascade,
  kind               varchar(20) not null check (kind in ('carried_into', 'changed_in', 'dropped_by_rbi', 'unknown')),
  successor_code     varchar(60) references obligation(code) on delete set null,
  cause              varchar(30) not null check (cause in ('document_ended', 'paragraph_deleted')),
  cause_document_id  bigint references document(id) on delete set null,
  effective_on       date,
  decided_by         varchar(10) not null check (decided_by in ('rules', 'editor')),
  actor              varchar(100) not null,
  note               varchar(1000),
  score              numeric(4, 3),
  decided_at         timestamptz not null default now(),
  -- Only carried_into and changed_in name a successor (it may go null later, when that duty is deleted with its document).
  constraint obligation_successor_code_check check (successor_code is null or kind in ('carried_into', 'changed_in'))
);
create index obligation_successor_kind_idx on obligation_successor (kind);
create index obligation_successor_successor_idx on obligation_successor (successor_code) where successor_code is not null;
