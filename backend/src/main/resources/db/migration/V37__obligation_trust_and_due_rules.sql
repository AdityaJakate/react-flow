-- R2 + U3: who checked an obligation and whether its quote is RBI's own words.
alter table obligation add column review_state   varchar(20) not null default 'unchecked'
  check (review_state in ('unchecked', 'reviewed'));
alter table obligation add column reviewed_by    varchar(100);
alter table obligation add column reviewed_at    timestamptz;
-- True once the quote was found word for word in the cited paragraphs. Only then is it shown as RBI's text.
alter table obligation add column quote_verified boolean not null default false;
-- True when the obligation is our own mapping (for example a penalty theme), not a duty RBI's text states.
alter table obligation add column mapping        boolean not null default false;

-- U2: when an obligation is due, as a rule rather than a line of text. due_on stays the fixed deadline.
alter table obligation add column due_kind        varchar(20)
  check (due_kind in ('fixed', 'recurring', 'event', 'ongoing', 'undated', 'takes_effect'));
alter table obligation add column due_frequency   varchar(20)
  check (due_frequency in ('daily', 'weekly', 'fortnightly', 'monthly', 'quarterly', 'half_yearly', 'annual'));
alter table obligation add column due_within_days int;
alter table obligation add column due_event       varchar(200);
-- The due wording exactly as it was given, kept beside the rule read from it.
alter table obligation add column due_text        varchar(300);
alter table obligation add column due_para        varchar(60);
-- When the duty starts, which is not a deadline.
alter table obligation add column effective_from  date;
-- An "as on 31 March" date the duty is measured at, kept apart from the deadline.
alter table obligation add column reference_date  varchar(60);
create index obligation_review_idx on obligation(review_state);

-- A person wrote these, so they count as reviewed (by an editor).
update obligation set review_state = 'reviewed' where source = 'editor';

-- R2: these seed obligations carried news lines and "In short:" summaries as their quote, which are not RBI's words.
-- The quote becomes the cited paragraph's stored text when that text is RBI's own, otherwise nothing.
-- The old line moves into the plain explanation only where there is none (none of them is empty today).
-- Fresh installs get the same from the seed pack.
create temporary table r2_obligation(code varchar(60) primary key) on commit drop;
insert into r2_obligation values
  ('o1'), ('o3'), ('o4'), ('o6'), ('o8'), ('o9'), ('o10'), ('o11'), ('o12'), ('o13'),
  ('o15'), ('o16'), ('o17'), ('o18'), ('o19');

update obligation o
   set plain = o.quote
  from r2_obligation r
 where r.code = o.code and o.source = 'editor' and coalesce(btrim(o.plain), '') = '';

update obligation o
   set quote = (select p.body from paragraph p
                 where p.document_id = o.document_id and p.no = o.para
                   and p.body is not null and p.body !~* '^\s*in short'
                 order by p.sort_order limit 1)
  from r2_obligation r
 where r.code = o.code and o.source = 'editor';
