-- Full text read from the regulator's own page, and where each piece of a document came from.
alter table document add column text_status varchar(40);
alter table document add column text_fetched_at timestamptz;
alter table document add column text_error varchar(300);
-- 'extract' means the summary lines quote the regulator's text; null means an editor wrote them.
alter table document add column summary_kind varchar(20);
-- 'pending' means nobody has set who it covers yet, so the text import may set it from the page.
alter table document add column applicability_from varchar(20);
create index document_text_status_idx on document (text_status);

-- Where an import should carry on next time, such as the next RBI notification id to try.
create table import_cursor (
  name   varchar(60) primary key,
  value  bigint not null
);
