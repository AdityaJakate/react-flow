-- Decision 0006: daily click totals also per entity type, the one the visitor picked in their own browser.
-- '' means the visitor hasn't picked one. Still no ID, IP address or time of a single click: only the day's total.
alter table activity_count add column entity_type varchar(30) not null default '';
alter table activity_count drop constraint activity_count_pkey;
alter table activity_count add primary key (day, document_code, action, detail, entity_type);
