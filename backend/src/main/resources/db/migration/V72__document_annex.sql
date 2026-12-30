-- Phase 3, E2: annexes that RBI's page links as PDFs (rbidocs.rbi.org.in), read into the document as a chapter
-- "Annex <label>" of their own. One row per linked PDF, with how reading it went, so a failure is visible and the next
-- reading of the page tries again. text_status: 'Loaded' (read into chapter chapter_code), 'In the page' (the page's own
-- text already holds that annex), 'No text' (a scanned PDF), 'Too large' (over 10 MB), 'Not allowed' (not one of RBI's
-- hosts), 'Failed' (error says why).
create table document_annex (
  id           bigserial    primary key,
  document_id  bigint       not null references document(id) on delete cascade,
  label        varchar(60)  not null,
  url          varchar(1000) not null,
  text_status  varchar(20)  not null check (text_status in ('Loaded', 'In the page', 'No text', 'Too large', 'Not allowed', 'Failed')),
  chapter_code varchar(20),
  bytes        int,
  pages        int,
  paragraphs   int,
  error        varchar(300),
  fetched_at   timestamptz  not null default now()
);
create unique index document_annex_document_url_idx on document_annex (document_id, url);
