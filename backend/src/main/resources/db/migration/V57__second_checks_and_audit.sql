-- Phase 2, C7 + C8: second checks by another editor, and the blind audit of accepted lines.

-- 'pending' while a second editor has to check the verdict; reason: what waits (an edit, a reject, a high-risk accept,
-- edit or add); from / at: who made it and when (a second check must be someone else).
alter table obligation add column second_check varchar(20) check (second_check in ('pending'));
alter table obligation add column second_check_reason varchar(30)
  check (second_check_reason in ('edit', 'reject', 'high_risk_accept', 'high_risk_edit', 'high_risk_add'));
alter table obligation add column second_check_from varchar(100);
alter table obligation add column second_check_at timestamptz;
create index obligation_second_check_idx on obligation (second_check) where second_check is not null;

-- A line sampled for a blind audit when it was checked. review_id: the verdict audited. sample_kind: accepted (10%),
-- high_risk (25%) or batch (20% of a batch). accepted_by is kept to keep the auditor apart from the editor, and is never
-- shown in the audit queue. status: open, passed, failed, or cancelled (the line changed or its batch reopened first).
create table obligation_audit (
  id              bigserial primary key,
  obligation_code varchar(60) not null references obligation(code) on delete cascade,
  review_id       bigint not null references obligation_review(id) on delete cascade,
  sample_kind     varchar(20) not null check (sample_kind in ('accepted', 'high_risk', 'batch')),
  duty_type       varchar(30),
  batch_id        varchar(40),
  accepted_by     varchar(100) not null,
  sampled_at      timestamptz not null default now(),
  status          varchar(20) not null default 'open' check (status in ('open', 'passed', 'failed', 'cancelled')),
  reason_code     varchar(30),
  note            varchar(1000),
  audited_by      varchar(100),
  audited_at      timestamptz
);
create index obligation_audit_open_idx on obligation_audit (status, sampled_at);
create index obligation_audit_code_idx on obligation_audit (obligation_code);
create index obligation_audit_done_idx on obligation_audit (audited_at) where audited_at is not null;
