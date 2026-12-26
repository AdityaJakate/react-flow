-- PR2 U6: more activity questions for NBFCs, and how well each entity type is covered.

-- 1. NBFC "What you do": append the new activities after the existing ones (whose values rules use), and a help line.
--    Safe to re-run: an option whose value is already there is not added again. A database whose NBFC schema has no
--    "activities" field yet (a fresh install, before the seed pack) is left alone: the seed pack carries the same list.
with new_option(value, label, ord) as (values
    ('goldLoan',         'Gold loans', 1),
    ('coLending',        'Co-lending with a bank', 2),
    ('digitalLending',   'Digital lending', 3),
    ('msme',             'MSME loans', 4),
    ('microfinance',     'Microfinance', 5),
    ('adFfmc',           'Authorised dealer or money changer (AD or FFMC)', 6),
    ('outsourcing',      'Outsourcing of financial services', 7),
    ('residualDeposits', 'Holds residual public deposits', 8),
    ('cicRegistered',    'Registered as a core investment company (CIC)', 9),
    ('listedDebt',       'Listed debt securities', 10)
)
update entity_type t
   set attribute_schema = jsonb_set(t.attribute_schema, '{fields}', (
       select jsonb_agg(
                case when f->>'key' <> 'activities' then f
                     else jsonb_set(f || jsonb_build_object('help', 'Leave out anything you''re not sure of.'), '{options}',
                            coalesce(f->'options', '[]'::jsonb) || coalesce((
                                select jsonb_agg(jsonb_build_object('value', o.value, 'label', o.label) order by o.ord)
                                  from new_option o
                                 where not exists (
                                       select 1 from jsonb_array_elements(coalesce(f->'options', '[]'::jsonb)) e
                                        where e->>'value' = o.value
                                           or (jsonb_typeof(e) = 'string' and e #>> '{}' = o.value))), '[]'::jsonb))
                end order by i)
         from jsonb_array_elements(t.attribute_schema->'fields') with ordinality as x(f, i)))
 where t.code = 'NBFC'
   and exists (select 1 from jsonb_array_elements(t.attribute_schema->'fields') f where f->>'key' = 'activities');

-- 2. Coverage per entity type:
--    edited  = a published document that applies to the type was written by an editor, or carries editor obligations;
--    ai_only = documents apply, but their write-ups are only AI;
--    none    = no document applies yet.
--    A document applies to a type when its rule names the type under attr "entityType" (is, or in a list).
alter table entity_type add column coverage varchar(10) not null default 'none'
    check (coverage in ('edited', 'ai_only', 'none'));

-- The one place the rule lives: run here, and again by CoverageService at every start-up so it stays true.
create or replace function refresh_entity_type_coverage() returns integer language sql as $$
    with applying as (
        select t.id as type_id, d.id as document_id, d.ai_status, d.summary_kind, d.summary
          from entity_type t
          join document d on d.published
           and jsonb_path_exists(d.applicability,
                   '$.** ? (@.attr == "entityType" && (@.is == $c || @.in[*] == $c))', jsonb_build_object('c', t.code))
    ), computed as (
        select t.id,
               case when exists (select 1 from applying a
                                  where a.type_id = t.id
                                    and ((a.ai_status is null and a.summary_kind is null
                                          and jsonb_array_length(coalesce(a.summary, '[]'::jsonb)) > 0)
                                         or exists (select 1 from obligation o
                                                     where o.document_id = a.document_id and o.source = 'editor'
                                                       and o.retired_at is null)))
                    then 'edited'
                    when exists (select 1 from applying a where a.type_id = t.id and a.ai_status = 'Done') then 'ai_only'
                    else 'none' end as coverage
          from entity_type t
    ), changed as (
        update entity_type t set coverage = c.coverage
          from computed c
         where c.id = t.id and t.coverage is distinct from c.coverage
        returning t.id
    )
    select count(*)::integer from changed;
$$;

select refresh_entity_type_coverage();

-- 3. "Not for you" was an action label on three editor documents; readers are now told what isn't matched instead.
update document set action_label = 'Check if it applies' where action_label = 'Not for you';
