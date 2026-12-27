-- RBI's list of withdrawn circulars, read whole by the app (crosswalk/WithdrawnListImporter) from
-- https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx during the nightly RBI import, at most once a day.
-- No RBI data is added here: only two columns the list gives that circular_crosswalk had no place for.

-- RBI's "Department" column (the RRA 2.0 section names the department that had issued the circular).
alter table circular_crosswalk add column old_department varchar(120);

-- The id in the address the row links to (NotificationUser.aspx?Id=12919 -> 12919), when the row has a link.
alter table circular_crosswalk add column old_link_id bigint;

comment on column circular_crosswalk.list_serial is
  'RBI''s S No. on the withdrawn list, the row''s place in the RRA 2.0 section (which has no S No.), or the row number in a Master Direction''s repeal list.';

create index circular_crosswalk_withdrawn_section_idx on circular_crosswalk (withdrawn_list_section) where source = 'withdrawn_list';
