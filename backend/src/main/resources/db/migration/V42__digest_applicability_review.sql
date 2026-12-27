-- PR "Habit" part 2: the weekly email digest (A4), who each duty covers (A11), review targets and error reports (A12).
-- No RBI-derived data here: only new tables and one new column. Nothing existing is changed.

-- 1. Weekly email digest. Double opt-in: a row starts 'pending' and becomes 'active' when its confirm link is opened.
--    Only the address and the reader's setup answers are kept: nothing else about the person.
--    Tokens are 32 random bytes, URL-safe base64 without padding (43 characters).
create table digest_subscription (
  id                bigserial primary key,
  email             varchar(320) not null,
  profile           jsonb not null check (jsonb_typeof(profile) = 'object'),
  confirm_token     varchar(64) unique,
  unsubscribe_token varchar(64) unique not null,
  status            varchar(20) not null default 'pending' check (status in ('pending', 'active', 'unsubscribed')),
  created_at        timestamptz not null default now(),
  confirmed_at      timestamptz,
  last_sent_at      timestamptz
);
create index digest_subscription_email_idx on digest_subscription (lower(email));
create index digest_subscription_status_idx on digest_subscription (status, created_at);

-- 2. Who a duty covers: 'inherited' while its rule is the document's own (as the AI and the seed set it),
--    'editor' once an editor sets it. An AI re-run keeps an editor's rule.
alter table obligation add column applicability_from varchar(20) not null default 'inherited'
  check (applicability_from in ('inherited', 'editor'));

-- 3. Review targets per entity type, set by editors. None are seeded: the editor decides the values.
create table review_target (
  entity_type_code varchar(30) primary key references entity_type(code) on delete cascade,
  target_percent   int not null check (target_percent between 0 and 100),
  target_by        date,
  note             varchar(300)
);

-- 4. "Report an error" on a duty. Only the message and the optional contact the reader typed are kept.
create table error_report (
  id              bigserial primary key,
  obligation_code varchar(60) not null references obligation(code) on delete cascade,
  message         text not null check (char_length(message) between 10 and 2000),
  contact         varchar(320),
  created_at      timestamptz not null default now(),
  status          varchar(20) not null default 'new' check (status in ('new', 'done'))
);
create index error_report_obligation_idx on error_report (obligation_code, created_at desc);
create index error_report_status_idx on error_report (status, created_at desc);
