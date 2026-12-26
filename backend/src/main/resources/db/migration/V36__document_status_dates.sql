-- U1 + R7: a document's status is computed from dates (when it comes into force, when and how it ended), not typed.
-- The old free-text status column stays as an editor's note. RBI's titles, numbers, text and dates are not changed.

alter table document add column effective_on       date;
alter table document add column ended_on           date;
alter table document add column end_kind           varchar(20) check (end_kind in ('Withdrawn', 'Superseded', 'Repealed'));
alter table document add column ended_by_id        bigint references document(id) on delete set null;
alter table document add column ended_note         varchar(300);
alter table document add column ended_source_url   varchar(500);
-- RBI's "Updated as on ..." line, read as a date.
alter table document add column updated_as_on_date date;
create index document_ended_by_idx on document(ended_by_id);

-- When one paragraph comes into force later than its document. Null means the same date as the document.
alter table paragraph add column effective_from date;

-- Reads the date formats this data uses: "1 Jan 2027", "April 1, 2027", "October 01, 2026" and "2026-07-01".
-- Anything else, such as "Repealed 28 Nov 2025" or "Not binding", is not a date.
create function pg_temp.rbi_date(t text) returns date language sql immutable as $$
  select case
    when btrim(t) ~* '^[0-9]{1,2} (jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec) [0-9]{4}$'
      then to_date(btrim(t), 'DD Mon YYYY')
    when btrim(t) ~* '^(january|february|march|april|may|june|july|august|september|october|november|december) [0-9]{1,2}, [0-9]{4}$'
      then to_date(btrim(t), 'FMMonth DD, YYYY')
    when btrim(t) ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$'
      then btrim(t)::date
  end
$$;

-- In force from the date in the effective text, else from the issue date. Drafts are never in force.
update document
   set effective_on = case when doc_type = 'Draft' then null else coalesce(pg_temp.rbi_date(effective_text), issued_on) end;

-- Two repeal notices take effect later than they were issued. Checked on RBI's own pages on 26 Dec 2026:
-- nt-13396 (RBI/DOR/2026-27/36, 27 Apr 2026) and nt-13785 (RBI/2026-27/330, 10 Dec 2026) both say the repeal
-- applies "with effect from April 01, 2027" / "with effect from April 1, 2027".
-- Without this the Directions they repeal would read as repealed three months early.
update document d set effective_on = v.starts
  from (values ('nt-13396', date '2027-04-01'), ('nt-13785', date '2027-04-01')) v(code, starts)
 where d.code = v.code;

update document
   set updated_as_on_date = coalesce(
         pg_temp.rbi_date((regexp_match(updated_as_on, 'updated as on\s+(.+)$', 'i'))[1]),
         pg_temp.rbi_date((regexp_match(status, 'updated as on\s+(.+)$', 'i'))[1]));

-- R7: 16 RBI notifications were typed 'Withdrawn' only because their titles say withdraw or repeal.
-- First, a notice titled "... Repeal Directions" that changes a Master Direction repeals it: say so on that Direction.
update document t
   set end_kind = 'Repealed', ended_by_id = n.id, ended_on = coalesce(n.effective_on, n.issued_on)
  from document_link l
  join document n on n.id = l.from_doc_id
 where l.to_doc_id = t.id and l.relation = 'Changes'
   and n.doc_type = 'Withdrawn' and n.code like 'nt-%' and n.title ilike '%Repeal Directions%'
   and t.doc_type = 'Master Direction';

update document_link l
   set relation = 'Repeals'
  from document n, document t
 where n.id = l.from_doc_id and t.id = l.to_doc_id and l.relation = 'Changes'
   and n.doc_type = 'Withdrawn' and n.code like 'nt-%' and n.title ilike '%Repeal Directions%'
   and t.doc_type = 'Master Direction';

update document set doc_type = 'Notification' where doc_type = 'Withdrawn' and code like 'nt-%';

-- The seed pack's repealed Scale Based Regulation Directions, 2023: a Master Direction that ended, not a type of its own.
-- (Fresh installs get the same from the seed pack, which loads after migrations.)
update document
   set doc_type = 'Master Direction', end_kind = 'Repealed', ended_on = date '2025-11-28',
       ended_by_id = (select w.id from document w where w.code = 'wd')
 where code = 'old';

-- R1: master circulars, checked against RBI's own pages on 26 Dec 2026 (tools/master-circulars/mc-verify.tsv).
-- 43 are on RBI's list of withdrawn circulars. The date they were withdrawn is not confirmed, so it stays empty.
update document d
   set end_kind = 'Withdrawn', ended_on = null,
       ended_note = 'On RBI''s list of withdrawn circulars',
       ended_source_url = 'https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx'
  from (values
  ('mc-12484'), ('mc-12280'), ('mc-12476'), ('mc-12670'), ('mc-12823'), ('mc-12828'),
  ('mc-12276'), ('mc-12471'), ('mc-12644'), ('mc-12820'), ('mc-12469'), ('mc-12647'),
  ('mc-12819'), ('mc-12344'), ('mc-12488'), ('mc-12655'), ('mc-12826'), ('mc-12283'),
  ('mc-12499'), ('mc-12658'), ('mc-12821'), ('mc-12288'), ('mc-12525'), ('mc-12827'),
  ('mc-12279'), ('mc-12654'), ('mc-12816'), ('mc-12281'), ('mc-12472'), ('mc-12657'),
  ('mc-12822'), ('mc-12642'), ('mc-12813'), ('mc-12278'), ('mc-12504'), ('mc-12652'),
  ('mc-12815'), ('mc-12282'), ('mc-12475'), ('mc-12656'), ('mc-12824'), ('mc-12600'),
  ('mc-12490')
  ) w(code)
 where d.code = w.code and d.doc_type = 'Master Circular';

-- 20 were replaced by a newer edition of the same master circular: ended by the next edition, on its issue date.
with superseded(code) as (values
  ('mc-12365'), ('mc-12468'), ('mc-12664'), ('mc-12807'), ('mc-12869'), ('mc-12275'),
  ('mc-12477'), ('mc-12650'), ('mc-12274'), ('mc-12474'), ('mc-12651'), ('mc-12367'),
  ('mc-12470'), ('mc-12649'), ('mc-12360'), ('mc-12493'), ('mc-12665'), ('mc-12277'),
  ('mc-12478'), ('mc-12643')
),
edition as (
  select id, code, issued_on, lower(regexp_replace(btrim(title), '\s+', ' ', 'g')) as series
    from document where doc_type = 'Master Circular'
),
next_edition as (
  select e.id, n.id as next_id, n.issued_on as next_on
    from edition e
    join superseded s on s.code = e.code
    cross join lateral (
      select x.id, x.issued_on from edition x
       where x.series = e.series and x.issued_on > e.issued_on
       order by x.issued_on, x.id limit 1) n
)
update document d
   set end_kind = 'Superseded', ended_by_id = ne.next_id, ended_on = ne.next_on
  from next_edition ne
 where d.id = ne.id;

drop function pg_temp.rbi_date(text);

-- A mismatch with RBI's pages must stop the deploy rather than show a wrong status.
do $$
declare
  withdrawn  int;
  superseded int;
begin
  select count(*) into withdrawn from document
   where doc_type = 'Master Circular' and end_kind = 'Withdrawn'
     and ended_source_url = 'https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx';
  select count(*) into superseded from document
   where doc_type = 'Master Circular' and end_kind = 'Superseded' and ended_by_id is not null and ended_on is not null;
  if withdrawn <> 43 then
    raise exception 'Expected 43 withdrawn master circulars, found %', withdrawn;
  end if;
  if superseded <> 20 then
    raise exception 'Expected 20 superseded master circulars, found %', superseded;
  end if;
end $$;
