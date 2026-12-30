-- Phase 2 review fixes (V56 to V65 are already applied on some databases, so the fixes come as a new step).

-- 1. The review record is append-only for deletes too: a row goes only with its duty (or the duty's document), by the
-- foreign key's cascade, which runs inside the key's own trigger. A DELETE sent straight at the table is refused.
create function obligation_review_no_direct_delete() returns trigger language plpgsql as $$
begin
  if pg_trigger_depth() < 2 then
    raise exception 'obligation_review is append-only: its rows go only with their duty';
  end if;
  return old;
end $$;
create trigger obligation_review_no_delete before delete on obligation_review
  for each row execute function obligation_review_no_direct_delete();

-- 2. Reports closed before statuses were recorded (V59) have no known close day: V59 used the day they were sent, so
-- V60 set their contacts to be deleted 90 days after that, often a day already past. Such a contact is kept 90 days
-- from today instead, so an editor who closed the report recently can still reply; the daily job deletes it then.
update report_contact c
   set delete_after = (now() at time zone 'Asia/Kolkata')::date + 90
  from error_report r
 where r.id = c.report_id
   and r.status_note = 'Closed before report statuses were recorded.'
   and c.delete_after is not null
   and c.delete_after < (now() at time zone 'Asia/Kolkata')::date + 90;
