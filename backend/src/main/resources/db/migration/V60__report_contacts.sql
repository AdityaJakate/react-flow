-- Phase 2, C11 (DPDP Act 2023): a reader's contact is kept apart from their report, used only to reply, and deleted 90
-- days after the report is closed. delete_after is set when the report closes and cleared if it opens again.
create table report_contact (
  report_id    bigint primary key references error_report(id) on delete cascade,
  contact      varchar(320) not null,
  delete_after date
);
create index report_contact_delete_idx on report_contact (delete_after) where delete_after is not null;

insert into report_contact (report_id, contact, delete_after)
select r.id, r.contact, case when r.closed_at is not null then (r.closed_at at time zone 'Asia/Kolkata')::date + 90 end
  from error_report r where r.contact is not null and btrim(r.contact) <> '';

alter table error_report drop column contact;
