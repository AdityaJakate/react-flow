-- Plain-language simplification by AI, written from each document's own text and tied to its paragraphs.
alter table document add column ai_status   varchar(40);
alter table document add column ai_at       timestamptz;
alter table document add column ai_model    varchar(60);
alter table document add column ai_error    varchar(300);
-- One or two sentences on what the document changes, for amendments and notifications.
alter table document add column ai_changes  text;
-- What the text says happens if an entity does not comply: [{"text": "...", "paras": ["12"]}].
alter table document add column ai_penalties jsonb not null default '[]';
create index document_ai_status_idx on document(ai_status);

-- "editor" for obligations a person wrote, "ai" for ones the AI read from the text.
alter table obligation add column source varchar(20) not null default 'editor';
