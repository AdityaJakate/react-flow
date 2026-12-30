-- Phase 3, E4: what applying each amendment to its parent's text did, one row per operation the grammar read. An
-- operation that can't be matched changes nothing and is recorded as failed with a plain reason; none is ever dropped.
-- status: applied (new versions written, or the text already read that way), failed, pending (the parent's text isn't
-- stored yet, or RBI hasn't fixed the date), manual (an editor applied it by hand, with a note).
create table amendment_application (
  id                     bigserial primary key,
  amendment_document_id  bigint not null references document(id) on delete cascade,
  parent_document_id     bigint references document(id) on delete cascade,
  op_index               int not null,
  operation              jsonb not null,
  op_sha                 varchar(64) not null,
  status                 varchar(20) not null check (status in ('applied', 'failed', 'pending', 'manual')),
  reason                 varchar(1000),
  effective_on           date,
  applied_at             timestamptz,
  versions_written       int not null default 0,
  decided_by             varchar(100),
  note                   varchar(1000),
  created_at             timestamptz not null default now(),
  updated_at             timestamptz not null default now()
);
-- One row per operation of an amendment on a parent (a null parent when no parent could be chosen).
create unique index amendment_application_op_idx
  on amendment_application (amendment_document_id, coalesce(parent_document_id, 0), op_index);
create index amendment_application_status_idx on amendment_application (status);
create index amendment_application_parent_idx on amendment_application (parent_document_id);
