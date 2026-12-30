-- Phase 2, C5: every editor verdict on a duty is kept (append-only), edited fields are locked against AI re-readings,
-- and rejected (or split / merged) AI duties are remembered so a later AI reading doesn't add them back.

-- Fields an editor changed: a later AI reading never overwrites them. Names: title, plain, due, para, address, dutyType,
-- functions (bearer comes with C3).
alter table obligation add column locked_fields jsonb not null default '[]'::jsonb;
-- The AI's own title and citation from its last reading, so a duty whose title or citation an editor changed is still
-- matched to the AI's next reading of it. Null for duties read before this (their title and para are the AI's).
alter table obligation add column ai_title varchar(400);
alter table obligation add column ai_para varchar(60);
-- Why a duty was retired by an editor ('rejected', 'split', 'merged'); null when an AI reading or a document's end retired it.
alter table obligation add column retired_reason varchar(20) check (retired_reason in ('rejected', 'split', 'merged'));
-- The codes that replace a split or merged duty.
alter table obligation add column replaced_by jsonb not null default '[]'::jsonb;
-- Why a checked duty went back to the queue: a second check or an audit found an error, or its batch was reopened.
alter table obligation add column reopened_reason varchar(30)
  check (reopened_reason in ('second_check_failed', 'audit_failed', 'batch_reopened'));

-- One row per verdict. Never updated (the trigger below refuses); rows go only when the duty itself is deleted with its
-- document. text_sha / ai_line_sha: SHA-256 (hex) of RBI's text and of the AI line the editor was shown. changes:
-- {"field": {"before": "...", "after": "..."}}. related_codes: the duties a split made or a merge retired.
create table obligation_review (
  id              bigserial primary key,
  obligation_code varchar(60) not null references obligation(code) on delete cascade,
  verdict         varchar(30) not null check (verdict in ('accept', 'edit', 'reject', 'split', 'merge', 'add', 'take_back',
                                                          'second_check_pass', 'second_check_fail')),
  reason_code     varchar(30) check (reason_code in ('condition_left_out', 'wrong_date_or_number', 'wrong_paragraph',
                                                     'not_entity_duty', 'withdrawn_rule', 'two_duties_in_one',
                                                     'wording_unclear', 'other')),
  note            varchar(1000),
  actor           varchar(100) not null,
  at              timestamptz not null default now(),
  text_sha        varchar(64),
  ai_line_sha     varchar(64),
  changes         jsonb not null default '{}'::jsonb,
  related_codes   jsonb not null default '[]'::jsonb,
  batch_id        varchar(40)
);
create index obligation_review_code_idx on obligation_review (obligation_code, at desc, id desc);
create index obligation_review_batch_idx on obligation_review (batch_id) where batch_id is not null;
create index obligation_review_at_idx on obligation_review (at);

create function obligation_review_append_only() returns trigger language plpgsql as $$
begin
  raise exception 'obligation_review is append-only: add a row instead of changing one';
end $$;
create trigger obligation_review_no_update before update on obligation_review
  for each row execute function obligation_review_append_only();

-- A duty an editor rejected, split or merged away, by what an AI reading would call it: the citation's paragraph keys
-- and the title's words. A new AI duty with the same fingerprint (or nearly the same words, same paragraphs) is not added.
-- withdrawn_at: the editor took the reject back.
create table obligation_rejection (
  id              bigserial primary key,
  document_id     bigint not null references document(id) on delete cascade,
  obligation_code varchar(60) not null,
  verdict         varchar(20) not null check (verdict in ('reject', 'split', 'merge')),
  para_keys       varchar(200) not null,
  title_tokens    text not null,
  title_sha       varchar(64) not null,
  actor           varchar(100) not null,
  at              timestamptz not null default now(),
  withdrawn_at    timestamptz
);
create index obligation_rejection_document_idx on obligation_rejection (document_id) where withdrawn_at is null;

-- Duties already checked keep that as their first verdict.
insert into obligation_review (obligation_code, verdict, note, actor, at)
select o.code, 'accept', 'Checked before review verdicts were recorded.', coalesce(o.reviewed_by, 'an editor'),
       coalesce(o.reviewed_at, now())
  from obligation o where o.review_state = 'reviewed';
