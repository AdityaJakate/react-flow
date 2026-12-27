-- PR4 A5 and A6: where an old circular went (crosswalk), and RBI's list of returns with the duties that name them.
-- Data comes in V44 (returns, from RBI's list) and V45 (rows of RBI's withdrawn-circulars list); the Master Direction
-- repeal lists are read by the app from stored RBI text (CrosswalkBackfill).

create table circular_crosswalk (
  id                     bigserial primary key,
  old_ref_no             varchar(200),
  old_title              text,
  old_date               date,
  -- The old circular's own page, as the RBI list links it.
  old_url                varchar(500),
  withdrawn_list_section varchar(80),
  -- RBI's S No. on the withdrawn list, or the row number in a Master Direction's repeal list.
  list_serial            int,
  to_document_id         bigint references document(id) on delete set null,
  to_para                varchar(60),
  source                 varchar(20) not null check (source in ('withdrawn_list', 'md_annex', 'editor')),
  source_url             varchar(500),
  read_on                date,
  -- The reference number with only letters and digits, lower case: "DOR.CRE.REC.No. 05/21" -> "dorcrerecno0521".
  ref_key                varchar(200) generated always as (regexp_replace(lower(coalesce(old_ref_no, '')), '[^a-z0-9]', '', 'g')) stored,
  search_vector          tsvector generated always as (
                           setweight(to_tsvector('english', coalesce(old_ref_no, '')), 'A')
                           || setweight(to_tsvector('english', coalesce(old_title, '')), 'B')) stored,
  check (old_ref_no is not null or old_title is not null)
);
create index circular_crosswalk_search_idx on circular_crosswalk using gin (search_vector);
create index circular_crosswalk_ref_key_idx on circular_crosswalk (ref_key);
create index circular_crosswalk_to_document_idx on circular_crosswalk (to_document_id);

create table rbi_return (
  id           bigserial primary key,
  -- RBI's S.No. on the list ("226.3" for the third return in row 226).
  sno          varchar(10) not null,
  code         varchar(60),
  name         text not null,
  frequency    varchar(200),
  department   varchar(60),
  filer        text,
  mode         varchar(100),
  entity_group varchar(60),
  -- RBI's footnote mark on the row ("@": Master Directions will be issued soon; "**": IBUs report as per IFSCA).
  footnote     varchar(4),
  source_url   varchar(500) not null,
  read_on      date not null,
  unique (source_url, sno)
);

-- Duties that name a return, found by ReturnMentions (our mapping); rebuilt by ReturnLinkBackfill.
create table obligation_return (
  obligation_id bigint not null references obligation(id) on delete cascade,
  return_id     bigint not null references rbi_return(id) on delete cascade,
  matched_on    varchar(10) not null check (matched_on in ('code', 'name')),
  primary key (obligation_id, return_id)
);
create index obligation_return_return_idx on obligation_return (return_id);
