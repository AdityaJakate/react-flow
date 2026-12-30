-- Phase 1, B9: each score of the register against the hand-checked ("golden") set, kept whole as JSON.
create table golden_run (
  id           bigserial primary key,
  ran_at       timestamptz not null,
  ran_by       varchar(100),
  golden_files integer not null,
  result       jsonb not null
);
create index golden_run_ran_at_idx on golden_run (ran_at desc);
