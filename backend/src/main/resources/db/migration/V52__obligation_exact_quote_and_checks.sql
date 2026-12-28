-- Phase 1, B1 + B2 + B5: where each obligation's quote sits in RBI's text, and the automatic checks on its words.

-- The cited clause as readers see it: "Ch IV, 2(1)(b)" or "Para 5.1". Set when the AI's answer is stored or re-anchored.
alter table obligation add column address varchar(80);

-- The exact quoted sentence: character offsets [quote_start, quote_end) into the stored text of the paragraph
-- labelled quote_para ("IV/2", "5.1", "Intro"), and the SHA-256 (hex) of that text when the offsets were taken.
-- quote_anchor says what the offsets refer to: 'paragraph' (RBI's stored paragraph text) or 'stored_quote' (the
-- paragraph text wasn't stored, so the offsets are into the obligation's own stored quote, which can't be checked yet).
alter table obligation add column quote_start integer;
alter table obligation add column quote_end integer;
alter table obligation add column quote_para varchar(60);
alter table obligation add column quote_source_sha varchar(64);
alter table obligation add column quote_anchor varchar(20) check (quote_anchor in ('paragraph', 'stored_quote'));
alter table obligation add column anchored_at timestamptz;
alter table obligation add constraint obligation_quote_span_check
  check (quote_start is null or (quote_start >= 0 and quote_end >= quote_start));

-- The citation fits paragraphs in more than one chapter (the trust gate's ambiguousCitations, which must be 0).
alter table obligation add column citation_ambiguous boolean not null default false;
-- An AI quote stored before chapters were told apart, in a document whose paragraph numbers repeat across chapters:
-- not shown until the re-anchor job places it (the trust gate's hiddenQuotesAwaitingReanchor, which must be 0).
alter table obligation add column awaiting_reanchor boolean not null default false;

-- The automatic checks, each true, false or null (can't check: RBI's text isn't stored), and one plain line per
-- problem. Recomputed when the AI's answer is stored, by the re-anchor job and by the morning trust check.
alter table obligation add column check_sentence_found boolean;
alter table obligation add column check_facts_match boolean;
alter table obligation add column check_meaning_kept boolean;
alter table obligation add column check_due_read boolean;
alter table obligation add column check_problems jsonb not null default '[]'::jsonb
  check (jsonb_typeof(check_problems) = 'array');
alter table obligation add column checked_at timestamptz;

-- AI obligations stored before this change, in documents whose paragraph numbers repeat across chapters, wait for
-- the re-anchor job. The morning trust check keeps this flag up to date as RBI's text is stored.
update obligation o set awaiting_reanchor = true
 where o.source = 'ai'
   and o.document_id in (
       select p.document_id from paragraph p
        where coalesce(btrim(p.body), '') <> '' and lower(ltrim(p.body)) not like 'in short%' and coalesce(btrim(p.no), '') <> ''
        group by p.document_id, lower(btrim(p.no))
       having count(distinct p.chapter_id) > 1);

create index obligation_awaiting_reanchor_idx on obligation(id) where awaiting_reanchor;
