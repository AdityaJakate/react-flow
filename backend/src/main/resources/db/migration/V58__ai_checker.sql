-- Phase 2, C9: the AI checker's answer on whether a duty's exact sentence supports it. It never sets a label; a
-- "partly" or "does not support" moves the duty up the review queue and lowers "passed automatic checks" to "AI draft".
create table obligation_check (
  id              bigserial primary key,
  obligation_code varchar(60) not null references obligation(code) on delete cascade,
  verdict         varchar(20) not null check (verdict in ('supports', 'partly', 'does_not_support')),
  reason          varchar(500),
  model           varchar(60),
  prompt_version  varchar(20) not null,
  -- SHA-256 (hex) of the duty line and sentence asked about: the same line isn't asked about twice.
  input_sha       varchar(64) not null,
  ai_run_id       bigint references ai_run(id) on delete set null,
  at              timestamptz not null default now()
);
create index obligation_check_code_idx on obligation_check (obligation_code, at desc, id desc);

-- The latest answer, kept on the duty for the label and the queue.
alter table obligation add column ai_check varchar(20) check (ai_check in ('supports', 'partly', 'does_not_support'));
alter table obligation add column ai_check_at timestamptz;
