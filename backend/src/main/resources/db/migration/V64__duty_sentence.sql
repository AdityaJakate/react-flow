-- Phase 2, C2: every sentence of RBI's text with duty words (shall, should, must, is required to, are advised to, ...)
-- and what settles it. para: the paragraph's label ("IV/2", "5.1", "Intro"); source: 'paragraph' (offsets into the
-- stored paragraph text) or 'stored_quote' (RBI's text isn't stored, so a duty's stored quote was read instead and the
-- offsets are into that quote). disposition: open (a possible missed duty), added (an editor added a duty for it),
-- covered (a live duty covers it: by the rules, or an editor picked the duty), no_duty (reason code + note; the rules
-- set not_entity_duty when the sentence's bearer is not the entity). decided_by 'rules' rows are worked out again on
-- every scan; an editor's decision stays while the sentence is in the text. A document with an open sentence is
-- "extraction incomplete": the trust gate counts it and the weekly email leaves it out.
create table duty_sentence (
  id              bigserial primary key,
  document_id     bigint not null references document(id) on delete cascade,
  para            varchar(60)  not null,
  address         varchar(80),
  source          varchar(20)  not null check (source in ('paragraph', 'stored_quote')),
  start_pos       integer      not null,
  end_pos         integer      not null,
  sentence        text         not null,
  sha             varchar(64)  not null,
  bearer          varchar(20)  not null default 'entity'
    check (bearer in ('entity', 'rbi', 'customer', 'auditor', 'other_body')),
  disposition     varchar(10)  not null default 'open' check (disposition in ('open', 'added', 'covered', 'no_duty')),
  obligation_code varchar(60),
  reason_code     varchar(30),
  note            varchar(1000),
  decided_by      varchar(100),
  decided_at      timestamptz,
  scanned_at      timestamptz  not null default now(),
  unique (document_id, para, sha),
  check (start_pos >= 0 and end_pos > start_pos)
);
create index duty_sentence_open_idx on duty_sentence (document_id) where disposition = 'open';
