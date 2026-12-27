-- U4: an obligation keeps its code when the AI reads its document again; a duty the new reading drops is retired,
-- not deleted. retired_at is for that case. A duty whose whole document ended is retired by that ending,
-- which the document's status already shows, so only retired_by_doc_id is set for it.
alter table obligation add column retired_at        timestamptz;
alter table obligation add column retired_by_doc_id bigint references document(id) on delete set null;

-- A2: what changed in the register, and which document's arrival changed it.
create table obligation_change (
  id             bigserial primary key,
  obligation_id  bigint not null references obligation(id) on delete cascade,
  document_id    bigint not null references document(id) on delete cascade,
  kind           varchar(20) not null check (kind in ('added', 'changed', 'retired', 'reviewed')),
  effective_from date,
  changed_at     timestamptz not null default now(),
  actor          varchar(100) not null,
  -- {"fields": {"title": {"old": "...", "new": "..."}}}
  detail         jsonb not null default '{}'
);
create index obligation_change_document_idx on obligation_change(document_id);
create index obligation_change_obligation_idx on obligation_change(obligation_id);

-- Every obligation there today was added by its own document.
insert into obligation_change(obligation_id, document_id, kind, effective_from, actor)
select o.id, o.document_id, 'added', coalesce(o.effective_from, d.effective_on), 'migration'
  from obligation o join document d on d.id = o.document_id;

-- A document ended by another (a newer edition, a repeal) retires its obligations, from the day it ended.
insert into obligation_change(obligation_id, document_id, kind, effective_from, actor, detail)
select o.id, d.ended_by_id, 'retired', d.ended_on, 'migration', jsonb_build_object('endKind', d.end_kind)
  from obligation o join document d on d.id = o.document_id
 where d.ended_by_id is not null;

update obligation o
   set retired_by_doc_id = d.ended_by_id
  from document d
 where d.id = o.document_id and d.ended_by_id is not null;
