-- Phase 2, C10: a reader's report has a type, a status the reader can follow with a private link, and a note.
alter table error_report add column type varchar(30) not null default 'other'
  check (type in ('date_or_deadline', 'who_it_covers', 'meaning_changed', 'missing_duty', 'other'));
alter table error_report add column status_note varchar(500);
alter table error_report add column status_changed_at timestamptz;
alter table error_report add column closed_at timestamptz;
-- 32 random bytes, URL-safe base64 without padding. Older reports have none: nobody was given a link for them.
alter table error_report add column token varchar(64) unique;

-- new -> received; done -> no_change (whether the duty was changed wasn't recorded, and the note says so).
alter table error_report drop constraint if exists error_report_status_check;
update error_report set status = 'received', status_changed_at = created_at where status = 'new';
update error_report set status = 'no_change', status_changed_at = created_at, closed_at = created_at,
       status_note = 'Closed before report statuses were recorded.' where status = 'done';
alter table error_report alter column status set default 'received';
alter table error_report add constraint error_report_status_check
  check (status in ('received', 'being_checked', 'fixed', 'no_change'));
