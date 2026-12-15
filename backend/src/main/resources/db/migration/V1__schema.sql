-- RBI Simplify schema. Kept regulator-neutral so other regulators and a compliance module can be added later.

create table regulator (
  id          bigserial primary key,
  code        varchar(20)  not null unique,
  name        varchar(200) not null,
  website     varchar(300)
);

create table entity_type (
  id               bigserial primary key,
  regulator_id     bigint not null references regulator(id),
  code             varchar(30)  not null unique,
  name             varchar(200) not null,
  description      text,
  attribute_schema jsonb not null default '{"fields":[]}',
  loaded           boolean not null default false,
  sort_order       int not null default 0
);

create table document (
  id              bigserial primary key,
  regulator_id    bigint not null references regulator(id),
  code            varchar(60)  not null unique,
  doc_type        varchar(40)  not null,
  title           text not null,
  short_title     varchar(200),
  ref_no          varchar(300),
  issued_on       date not null,
  effective_text  varchar(200),
  status          varchar(200),
  addressee       varchar(300),
  line            text,
  preamble        text,
  source_url      varchar(500),
  summary         jsonb not null default '[]',
  action_label    varchar(100),
  applicability   jsonb,
  reason          text,
  not_reason      text,
  todos           jsonb not null default '[]',
  deadline_on     date,
  deadline_what   varchar(300),
  published       boolean not null default true,
  search_vector   tsvector,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);
create index document_issued_idx on document(issued_on desc);
create index document_search_idx on document using gin(search_vector);

create table document_version (
  id           bigserial primary key,
  document_id  bigint not null references document(id) on delete cascade,
  label        varchar(100) not null,
  dated        varchar(60),
  note         text,
  is_current   boolean not null default false,
  sort_order   int not null default 0
);

create table chapter (
  id           bigserial primary key,
  document_id  bigint not null references document(id) on delete cascade,
  code         varchar(30) not null,
  name         varchar(300) not null,
  rule_label   varchar(300),
  applicability jsonb,
  sort_order   int not null default 0
);

create table paragraph (
  id            bigserial primary key,
  chapter_id    bigint not null references chapter(id) on delete cascade,
  document_id   bigint not null references document(id) on delete cascade,
  no            varchar(60) not null,
  heading       varchar(300),
  body          text,
  plain         text,
  note          text,
  history       jsonb not null default '[]',
  refs          jsonb not null default '[]',
  change_label  varchar(200),
  sort_order    int not null default 0,
  search_vector tsvector
);
create index paragraph_doc_idx on paragraph(document_id);
create index paragraph_search_idx on paragraph using gin(search_vector);

create table document_link (
  id           bigserial primary key,
  from_doc_id  bigint not null references document(id) on delete cascade,
  to_doc_id    bigint not null references document(id) on delete cascade,
  relation     varchar(60) not null,
  sort_order   int not null default 0
);

create table comparison (
  id           bigserial primary key,
  document_id  bigint not null unique references document(id) on delete cascade,
  old_label    varchar(100),
  new_label    varchar(100),
  line         text
);

create table comparison_row (
  id             bigserial primary key,
  comparison_id  bigint not null references comparison(id) on delete cascade,
  para           varchar(60),
  kind           varchar(30) not null,
  old_text       text,
  new_text       text,
  note           text,
  sort_order     int not null default 0
);

create table obligation (
  id            bigserial primary key,
  code          varchar(60) not null unique,
  document_id   bigint not null references document(id) on delete cascade,
  para          varchar(60),
  title         varchar(400) not null,
  plain         text,
  quote         text,
  steps         jsonb not null default '[]',
  priority      varchar(20) not null default 'Medium',
  due_on        date,
  applicability jsonb,
  sort_order    int not null default 0
);

create table penalty (
  id            bigserial primary key,
  code          varchar(60) not null unique,
  regulator_id  bigint not null references regulator(id),
  order_date    date not null,
  press_date    date,
  press_url     varchar(500),
  entity_name   varchar(300) not null,
  amount_lakh   numeric(12,2),
  finding       text,
  document_id   bigint references document(id) on delete set null,
  para          varchar(60),
  rule_note     text,
  steps         jsonb not null default '[]'
);

create table feed_source (
  id           bigserial primary key,
  regulator_id bigint not null references regulator(id),
  name         varchar(100) not null,
  url          varchar(500) not null unique,
  enabled      boolean not null default true,
  last_run_at  timestamptz,
  last_error   text
);

create table inbox_item (
  id            bigserial primary key,
  feed_id       bigint not null references feed_source(id) on delete cascade,
  guid          varchar(500) not null unique,
  title         text not null,
  link          varchar(500),
  published_at  timestamptz,
  fetched_at    timestamptz not null default now(),
  status        varchar(20) not null default 'NEW',
  document_id   bigint references document(id) on delete set null
);
create index inbox_status_idx on inbox_item(status, published_at desc);

create table app_user (
  id             bigserial primary key,
  username       varchar(100) not null unique,
  password_hash  varchar(200) not null,
  role           varchar(30) not null default 'EDITOR',
  created_at     timestamptz not null default now()
);

create table audit_log (
  id          bigserial primary key,
  actor       varchar(100),
  action      varchar(60) not null,
  entity      varchar(60) not null,
  entity_id   varchar(100),
  detail      jsonb,
  at          timestamptz not null default now()
);

-- Full text search kept up to date by triggers
create function document_search_update() returns trigger as $$
begin
  new.search_vector := setweight(to_tsvector('english', coalesce(new.title,'') || ' ' || coalesce(new.short_title,'')), 'A')
    || setweight(to_tsvector('english', coalesce(new.ref_no,'') || ' ' || coalesce(new.line,'')), 'B')
    || setweight(to_tsvector('english', coalesce(new.summary::text,'')), 'C');
  new.updated_at := now();
  return new;
end $$ language plpgsql;
create trigger document_search_trg before insert or update on document for each row execute function document_search_update();

create function paragraph_search_update() returns trigger as $$
begin
  new.search_vector := setweight(to_tsvector('english', coalesce(new.heading,'')), 'A')
    || setweight(to_tsvector('english', coalesce(new.body,'') || ' ' || coalesce(new.plain,'')), 'B');
  return new;
end $$ language plpgsql;
create trigger paragraph_search_trg before insert or update on paragraph for each row execute function paragraph_search_update();
