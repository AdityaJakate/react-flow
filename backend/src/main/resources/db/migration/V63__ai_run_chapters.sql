-- Phase 2, C1: a document read chapter by chapter has one ai_run row for the document (job 'ai-simplify', the totals)
-- and one row per call (job 'ai-simplify-chapter', chunk = the part's label, parent_run_id = the document row).
-- cap_hit: that call returned more duties than the per-call limit of 25, so its part may hold more. A document read in
-- one call carries cap_hit on its own row. Chapter rows are left out of the monthly budget sum, because the document row
-- already carries their tokens.
alter table ai_run add column chunk varchar(200);
alter table ai_run add column cap_hit boolean not null default false;
alter table ai_run add column parent_run_id bigint references ai_run(id) on delete cascade;
create index ai_run_parent_idx on ai_run (parent_run_id) where parent_run_id is not null;
