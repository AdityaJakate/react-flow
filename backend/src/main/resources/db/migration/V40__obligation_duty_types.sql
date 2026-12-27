-- U5 + R3: what kind of duty an obligation is and who carries it out, in place of the AI's priority.
-- The priority column stays as it is; the API no longer shows it.
alter table obligation add column duty_type varchar(20)
  check (duty_type in ('policy', 'return', 'disclosure', 'board_approval', 'process', 'prohibition', 'records'));
-- The functions that carry the duty out, as a JSON array of: board, acb, rmc, alco, itsc_ciso, cco,
-- principal_officer, nodal_officer, internal_audit, credit, ops.
alter table obligation add column functions jsonb not null default '[]'::jsonb
  check (jsonb_typeof(functions) = 'array');
-- Who set duty_type and functions: our keyword rules, the AI, or an editor. Null until the start-up backfill.
alter table obligation add column classified_by varchar(20)
  check (classified_by in ('rules', 'ai', 'editor'));
-- Our mapping: RBI has penalised this theme (a penalty under the obligation's document and paragraph).
-- Recomputed by the start-up backfill.
alter table obligation add column penalised_theme boolean not null default false;

create index obligation_unclassified_idx on obligation(id) where classified_by is null;
