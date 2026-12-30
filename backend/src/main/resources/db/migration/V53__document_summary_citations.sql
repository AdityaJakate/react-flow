-- Phase 1, B3: the paragraphs each AI summary sentence cites, parallel to document.summary (one JSON array of
-- labels such as ["IV/2", "5"] per sentence; [] for a sentence that cites none). Older summaries have none, so they
-- stay marked as AI drafts until the document is simplified again.
alter table document add column summary_citations jsonb not null default '[]'::jsonb
  check (jsonb_typeof(summary_citations) = 'array');
