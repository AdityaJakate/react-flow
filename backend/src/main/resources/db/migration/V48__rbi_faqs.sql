-- PR5 A13: RBI's FAQs, their questions, and links from a question to the Directions (and paragraphs) it names.
-- RBI's words are stored unchanged. The app fills these tables itself (faq/FaqImporter, a weekly step of the nightly
-- RBI import); V49 seeds the one FAQ page read in full while building this. Links are rebuilt by faq/FaqLinkBackfill.

create table rbi_faq (
  id           bigserial primary key,
  -- RBI's FAQ id: the Id= of https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=...
  external_id  varchar(20)  not null unique,
  title        text         not null,
  -- The heading RBI lists the FAQ under on its FAQ index ("Non-banking").
  department   varchar(120),
  source_url   varchar(500) not null,
  pdf_url      varchar(500),
  -- The date RBI prints on the page ("Date : Nov 11, 2026").
  issued_on    date,
  read_on      date         not null,
  -- SHA-256 of the page's questions as read, to tell a changed page from an unchanged one; null for seeded rows.
  content_hash varchar(64),
  created_at   timestamptz  not null default now(),
  updated_at   timestamptz  not null default now()
);

create table faq_item (
  id            bigserial primary key,
  faq_id        bigint  not null references rbi_faq(id) on delete cascade,
  -- RBI's order of questions on the page, from 1.
  sort_order    int     not null,
  -- RBI's own number for the question as printed ("14", "Q12"); numbers can repeat on a page.
  no            varchar(20),
  -- The heading RBI groups the question under, when the page has one ("A. Definitions").
  section       text,
  question      text    not null,
  -- Paragraphs separated by a blank line; list items on their own line, starting with "• ".
  answer        text    not null,
  -- RBI's links inside the question and answer: [{"field": "question"|"answer", "start", "end", "url"}], offsets in
  -- characters of that field.
  citations     jsonb   not null default '[]'::jsonb,
  search_vector tsvector generated always as (
                  setweight(to_tsvector('english', question), 'A')
                  || setweight(to_tsvector('english', answer), 'B')
                  || setweight(to_tsvector('english', coalesce(section, '')), 'C')) stored,
  unique (faq_id, sort_order)
);
create index faq_item_search_idx on faq_item using gin (search_vector);

create table faq_link (
  id          bigserial primary key,
  faq_item_id bigint      not null references faq_item(id) on delete cascade,
  document_id bigint      not null references document(id) on delete cascade,
  -- Our paragraph number (paragraph.no) when the FAQ names one we hold; null for the document as a whole.
  para        varchar(60),
  -- rbi_cites: RBI's FAQ itself names the Direction (by link, title or reference number), and the paragraph if any.
  -- our_mapping: we matched the question to the Direction by its title words only.
  link_kind   varchar(20) not null check (link_kind in ('rbi_cites', 'our_mapping')),
  -- What matched, in plain English, for the reader's tooltip.
  matched_on  text        not null
);
create unique index faq_link_uq on faq_link (faq_item_id, document_id, coalesce(para, ''), link_kind);
create index faq_link_document_idx on faq_link (document_id);
