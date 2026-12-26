-- Daily totals only. Nothing about a visitor is stored, so there is nothing personal to protect or delete.
create table activity_count (
  day            date not null,
  -- Not a foreign key: the totals must stay when a document is deleted.
  document_code  varchar(60) not null,
  action         varchar(20) not null check (action in ('OPEN_DOCUMENT', 'OPEN_TAB', 'OPEN_RBI')),
  detail         varchar(30) not null default '',
  clicks         bigint not null default 0,
  people         bigint not null default 0,
  primary key (day, document_code, action, detail)
);
