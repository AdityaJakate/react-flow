-- Phase 3, E3: RBI's text is never overwritten without a version. Each stored text of a paragraph is a version, valid
-- from valid_from (inclusive) to valid_to (exclusive; null while it is the latest). paragraph.body stays the text valid
-- today (the fast path every reader uses); paragraph_version keeps every text with who made it.
--
-- address: the paragraph's stable key in its document, '<chapter code>/<number>' ('c2/5.1'), with '#2', '#3' when one
-- chapter stores the same number twice. made_by / closed_by: 'import' (RBI's page), 'editor' (text written here) or
-- 'amendment:<code>'. A version whose valid_to equals valid_from was replaced the same day: never in force, kept.
create table paragraph_version (
  id            bigserial primary key,
  document_id   bigint not null references document(id) on delete cascade,
  paragraph_id  bigint references paragraph(id) on delete set null,
  address       varchar(120) not null,
  chapter_code  varchar(30),
  chapter_name  varchar(300),
  chapter_sort  int not null default 0,
  no            varchar(60),
  heading       varchar(300),
  body          text,
  sha           varchar(64),
  sort_order    int not null default 0,
  source_url    varchar(500),
  fetched_at    timestamptz,
  valid_from    date not null,
  valid_to      date,
  made_by       varchar(80) not null,
  closed_by     varchar(80),
  created_at    timestamptz not null default now(),
  constraint paragraph_version_dates_check check (valid_to is null or valid_to >= valid_from)
);
create index paragraph_version_document_idx on paragraph_version (document_id, address, valid_from);
-- At most one version per paragraph is open (has no end yet).
create unique index paragraph_version_open_idx on paragraph_version (document_id, address) where valid_to is null;
create index paragraph_version_paragraph_idx on paragraph_version (paragraph_id) where paragraph_id is not null;
-- The daily job looks for versions that start or end around today.
create index paragraph_version_from_idx on paragraph_version (valid_from);
create index paragraph_version_to_idx on paragraph_version (valid_to) where valid_to is not null;

-- Backfill: one version per stored paragraph, valid from its document's issue date (or effective date, or the day it
-- was added here). One set-based insert: no row-by-row work, safe on a server with every Master Direction's text.
-- RBI's text (a document read from RBI's page) is made by 'import'; any other stored text by 'editor'.
insert into paragraph_version (document_id, paragraph_id, address, chapter_code, chapter_name, chapter_sort, no, heading,
                               body, sha, sort_order, source_url, fetched_at, valid_from, made_by)
select p.document_id, p.id,
       left(c.code || '/' || coalesce(nullif(btrim(p.no), ''), '#p' || p.sort_order)
            || case when n.nth > 1 then '#' || n.nth else '' end, 120),
       c.code, c.name, c.sort_order, p.no, p.heading, p.body,
       case when p.body is null then null else encode(sha256(convert_to(p.body, 'UTF8')), 'hex') end,
       p.sort_order, d.source_url, d.text_fetched_at,
       coalesce(d.issued_on, d.effective_on, d.created_at::date, current_date),
       case when d.text_status = 'Loaded' then 'import' else 'editor' end
  from paragraph p
  join chapter c on c.id = p.chapter_id
  join document d on d.id = p.document_id
  -- Numbered within the document's chapter code (not the chapter row), so that two chapters stored with the same code
  -- can never give two open versions the same address (which the unique index above would refuse).
  join (select p2.id, row_number() over (partition by p2.document_id, c2.code,
                                                      lower(coalesce(nullif(btrim(p2.no), ''), '#p' || p2.sort_order))
                                         order by c2.sort_order, c2.id, p2.sort_order, p2.id) as nth
          from paragraph p2 join chapter c2 on c2.id = p2.chapter_id) n on n.id = p.id;
