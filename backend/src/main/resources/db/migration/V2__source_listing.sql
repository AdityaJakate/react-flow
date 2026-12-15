-- Where a document comes from on the regulator's own site, so a full catalogue can be loaded
-- and kept in step with it. Regulator-neutral: external_id is the regulator's own id for the item.

create table source_listing (
  id            bigserial primary key,
  regulator_id  bigint not null references regulator(id),
  external_id   varchar(30)  not null,
  category      varchar(60)  not null,
  name          varchar(200) not null,
  url           varchar(500) not null,
  sort_order    int not null default 0,
  unique (regulator_id, external_id)
);

alter table document add column external_id   varchar(30);
alter table document add column listing_id    bigint references source_listing(id) on delete set null;
alter table document add column updated_as_on varchar(60);
alter table document add constraint document_external_uq unique (regulator_id, external_id);
create index document_listing_idx on document(listing_id);

-- Documents already loaded from a seed pack get RBI's id from their Master Direction link.
update document d
   set external_id = substring(d.source_url from '[?&][iI]d=([0-9]+)')
  from regulator r
 where r.id = d.regulator_id and r.code = 'RBI'
   and d.source_url ilike '%BS_ViewMasDirections.aspx%';
