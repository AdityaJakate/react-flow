-- PR "Bridge" part A.
-- 1. A6 part 2: an editor-checked due rule on each return of RBI's list (rbi_return, V43/V44). RBI's list gives no due
--    dates, so nothing is filled here: only an editor sets these, from the paragraph that states when the return is due
--    (PUT /api/admin/returns/{id}/due, read with the same DueRuleParser as duties). The vocabulary is obligation's (V38).
-- 2. U10: the statutory section under which RBI fines each kind of entity, stored only where we read the Act's own
--    words (or RBI's own page quoting the section) and recorded the URL and the day we read it.

alter table rbi_return
  add column due_kind        varchar(20) check (due_kind in ('fixed', 'recurring', 'event', 'ongoing', 'takes_effect')),
  add column due_frequency   varchar(20) check (due_frequency in ('daily', 'weekly', 'fortnightly', 'monthly', 'quarterly',
                                                                   'half_yearly', 'annual')),
  add column due_within_days integer check (due_within_days > 0),
  add column due_event       varchar(300),
  add column due_on          date,
  add column due_reference   varchar(60),
  -- The editor's due wording, as typed (RBI's words from the paragraph), and where it comes from.
  add column due_text        varchar(300),
  add column due_para        varchar(60),
  add column due_doc_id      bigint references document(id) on delete set null,
  add column checked_by      varchar(100),
  add column checked_at      timestamptz,
  -- A rule is stored only together with who checked it and when, and never without its wording.
  add constraint rbi_return_due_checked check (
    (due_kind is null and due_text is null and checked_at is null)
    or (due_kind is not null and due_text is not null and due_para is not null and checked_at is not null));

comment on column rbi_return.due_kind is 'Set only by an editor (checked_by/checked_at); null = not checked: "Check the paragraph".';

create table penalty_power (
  id           bigserial primary key,
  -- Our grouping of penalised entities (penalty/EntityGroup): BANK, COOP_BANK, RRB, NBFC, HFC, PSO, OTHER.
  entity_group varchar(20)  not null check (entity_group in ('BANK', 'COOP_BANK', 'RRB', 'NBFC', 'HFC', 'PSO', 'OTHER')),
  act          varchar(200) not null,
  section      varchar(200) not null,
  label        varchar(300) not null,
  source_url   varchar(500) not null,
  read_on      date         not null,
  -- Only rows read in the Act's words (or RBI's page quoting them) are true; false rows are never shown publicly.
  checked      boolean      not null default false,
  -- What we read, where: kept so a reviewer can check it again.
  evidence     text         not null,
  unique (entity_group, act, section)
);

-- All read on 26 Dec 2026 in a browser and with WebFetch. RBI publishes the Acts' text on its Publications pages.
insert into penalty_power (entity_group, act, section, label, source_url, read_on, checked, evidence) values
  ('BANK', 'Banking Regulation Act, 1949', 'Section 47A(1)(c) read with Section 46(4)(i)',
   'RBI''s power to fine a bank for not complying with the Act or a direction made under it',
   'https://www.rbi.org.in/scripts/PublicationsView.aspx?id=16143', '2026-12-26', true,
   'RBI''s text of the Act (as amended to 19-4-2021). s.47A heading "Power of Reserve Bank to impose penalty"; 47A(1): "the Reserve Bank may impose on such banking company-"; 47A(1)(c): "where the contravention or default is of the nature referred to in sub-section (4) of section 46, a penalty not exceeding one crore rupees or twice the amount involved ..."; 46(4): "If any other provision of this Act is contravened or if any default is made in-"; 46(4)(i): "complying with any requirement of this Act or of any order, rule or direction made or condition imposed there under".'),
  ('COOP_BANK', 'Banking Regulation Act, 1949', 'Section 47A(1)(c) read with Sections 46(4)(i) and 56',
   'RBI''s power to fine a co-operative bank: the Act applies to co-operative banks through section 56',
   'https://www.rbi.org.in/scripts/PublicationsView.aspx?id=16143', '2026-12-26', true,
   'RBI''s text of the Act: s.56 "Act to apply to co-operative societies subject to modifications": "the provisions of this Act ... shall apply to, or in relation to, co-operative societies as they apply to, or in relation to banking companies subject to the following modifications"; 47A and 46(4)(i) as for banks. RBI press releases quote "section 47A(1)(c) read with sections 46(4)(i) and 56 of the Banking Regulation Act, 1949": https://www.rbi.org.in/commonman/Upload/English/PressRelease/PDFs/PR955EN24082026.pdf (24 Aug 2026), PR484EN18062026.pdf (18 Jun 2026), PR461.pdf (15 Jun 2026).'),
  ('NBFC', 'Reserve Bank of India Act, 1934', 'Section 58G(1)(b) read with Section 58B(5)(aa)',
   'RBI''s power to fine an NBFC for not complying with a direction or order made under Chapter IIIB',
   'https://rbi.org.in/Scripts/PublicationsView.aspx?id=6449', '2026-12-26', true,
   'RBI''s text of the Act (as amended by the Finance Act, 2022). s.58G "Power of Bank to impose fine"; 58G(1): "if the contravention or default of the nature referred to in section 58B is committed by a non-banking financial company, the Bank may impose on such non-banking financial company"; 58G(1)(b): "where the contravention or default is under sub-section (4A) or clause (a) or clause (aa) of sub-section (5) of section 58B, a penalty not exceeding [ten lakh rupees] or twice the amount involved ..."; 58B(5)(aa): "fails to comply with any direction given or order made by the Bank under any of the provisions of Chapter IIIB". RBI press release on Fusion Finance Limited (20 Nov 2026, https://www.rbi.org.in/Scripts/BS_PressReleaseDisplay.aspx?prid=64015) quotes "section 58G(1)(b) read with section 58B(5)(aa) of the Reserve Bank of India Act, 1934".'),
  ('HFC', 'National Housing Bank Act, 1987', 'Section 52A',
   'RBI''s power to fine a housing finance company',
   'https://www.rbi.org.in/scripts/BS_PressReleaseDisplay.aspx?prid=58654', '2026-12-26', true,
   'RBI''s press release "RBI imposes monetary penalty on Housing and Urban Development Corporation Limited" (6 Sep 2024): imposed "under the provisions of Section 52A of the National Housing Bank Act, 1987". NHB''s own text of the Act amended up to 2023 (https://www.nhb.org.in/wp-content/uploads/2024/02/NHB-Act-amended-upto-2023.pdf) lists "52A. Power of National Housing Bank and Reserve Bank to impose fine." The body of s.52A itself could not be read (the page text is cut before it).'),
  ('PSO', 'Payment and Settlement Systems Act, 2007', 'Section 30',
   'RBI''s power to fine a payment system operator',
   'https://rbi.org.in/Scripts/PublicationsView.aspx?id=21042', '2026-12-26', true,
   'RBI''s text of the Act as amended up to 2019 (page dated 29 Apr 2022): "30. Power of Reserve Bank to impose fines."; 30(1): "Notwithstanding anything contained in section 26, if a contravention or default of the nature referred to ..." RBI press release on Obopay Mobile Technology India Private Limited (18 Aug 2022, https://www.rbi.org.in/scripts/BS_PressReleaseDisplay.aspx?prid=54224): "in exercise of powers vested in RBI under Section 30 of the Payment and Settlement Systems Act, 2007".');
