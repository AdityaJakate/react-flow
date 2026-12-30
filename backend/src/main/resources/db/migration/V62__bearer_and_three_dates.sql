-- Phase 2, C3 + C4: who must do a duty, and its three dates.

-- Who RBI's sentence makes do it. Only 'entity' duties are in the register; the others stay stored (not deleted), shown
-- to editors under "Not the entity's duty", and never count as missed duties. bearer_from: who set it (rules, ai,
-- editor); null for rows from before bearers were read, which count as the entity's until the backfill job reads them.
-- A constant default: no table rewrite on 22k rows.
alter table obligation add column bearer varchar(20) not null default 'entity'
  check (bearer in ('entity', 'rbi', 'customer', 'auditor', 'other_body'));
alter table obligation add column bearer_from varchar(10) check (bearer_from in ('rules', 'ai', 'editor'));
create index obligation_bearer_idx on obligation (bearer) where bearer <> 'entity';

-- issued_on: the document's issue date. in_force_from: when the duty starts applying (the duty's own "with effect
-- from" wording, else its document's commencement sentence, else its effective date, else its issue date).
-- first_due_on: the first due date on or after in_force_from, when the due rule names exact days (a fixed date, or the
-- next date of a recurring duty). Null until the backfill job or a new reading sets them.
alter table obligation add column issued_on date;
alter table obligation add column in_force_from date;
alter table obligation add column first_due_on date;
