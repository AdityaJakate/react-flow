-- Phase 3, E3 / E4: a checked duty that goes back to "to check" because RBI's text changed (a new reading of RBI's page,
-- or an amendment taking effect) gets a review row (verdict 'reopen') with the reason, and keeps it as its reopened
-- reason. A duty whose paragraph an amendment deleted is retired with reason 'amended'.
-- The inline checks of V56 got PostgreSQL's default names; each is replaced in one statement (a scan of 22k rows).
alter table obligation drop constraint if exists obligation_retired_reason_check,
  add constraint obligation_retired_reason_check check (retired_reason in ('rejected', 'split', 'merged', 'amended'));
alter table obligation drop constraint if exists obligation_reopened_reason_check,
  add constraint obligation_reopened_reason_check
  check (reopened_reason in ('second_check_failed', 'audit_failed', 'batch_reopened', 'rbi_text_changed', 'amendment_applied'));
alter table obligation_review drop constraint if exists obligation_review_verdict_check,
  add constraint obligation_review_verdict_check
  check (verdict in ('accept', 'edit', 'reject', 'split', 'merge', 'add', 'take_back', 'second_check_pass', 'second_check_fail',
                     'reopen'));
alter table obligation_review drop constraint if exists obligation_review_reason_code_check,
  add constraint obligation_review_reason_code_check
  check (reason_code in ('condition_left_out', 'wrong_date_or_number', 'wrong_paragraph', 'not_entity_duty', 'withdrawn_rule',
                         'two_duties_in_one', 'wording_unclear', 'other', 'rbi_text_changed', 'amendment_applied'));
