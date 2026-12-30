-- Phase 2, C13: older RBI names for classes of regulated entities, read as today's entity type and, where the old class
-- fixes it, the Scale Based Regulation layer and NBFC type (the NBFC setup questions' own values). layers is null where
-- the layer depends on the entity's size or on RBI naming it; the note says how. also_written: other spellings RBI's
-- text uses, separated by "|", read as the same class. Only codes that exist in entity_type are mapped: each row is
-- inserted from entity_type, so a database without that type gets no row for it.
create table entity_class_alias (
  old_name             varchar(40)  primary key,
  new_entity_type_code varchar(30)  not null references entity_type(code) on delete cascade,
  layers               jsonb,
  nbfc_type            varchar(20),
  also_written         varchar(300),
  note                 text         not null
);

insert into entity_class_alias (old_name, new_entity_type_code, layers, nbfc_type, also_written, note)
select v.old_name, t.code, v.layers::jsonb, v.nbfc_type, v.also_written, v.note
  from (values
    ('NBFC-ND-SI', null, null,
     'systemically important non-deposit taking NBFCs|systemically important non-deposit taking non-banking financial companies|NBFC-NDSI',
     'Non-deposit taking NBFCs with assets of Rs 500 crore and above (before Scale Based Regulation). Depends on size: Middle Layer at Rs 1,000 crore of assets or more, Base Layer below that; Upper Layer only when RBI names it.'),
    ('NBFC-ND', null, null, 'non-deposit taking NBFCs|non-deposit taking non-banking financial companies',
     'Non-deposit taking NBFCs. Depends on size: Base Layer below Rs 1,000 crore of assets, Middle Layer at or above it (older texts sometimes use the name for NBFC-ND-SI too). HFCs, IFCs and CICs are Middle Layer whatever their size.'),
    ('NBFC-D', '["Middle Layer", "Upper Layer"]', null, 'deposit taking NBFCs|deposit taking non-banking financial companies|NBFCs accepting public deposits',
     'Deposit taking NBFCs are in the Middle Layer whatever their size, or the Upper Layer when RBI names them.'),
    ('NBFC-ICC', null, 'ICC', 'investment and credit companies',
     'Investment and Credit Companies. Depends on size: Base Layer below Rs 1,000 crore of assets (non-deposit taking), Middle Layer at or above it or when taking deposits.'),
    ('NBFC-AFC', null, 'ICC', 'asset finance companies',
     'Asset Finance Companies were merged into Investment and Credit Companies in February 2019. The layer depends on size, as for NBFC-ICC.'),
    ('NBFC-LC', null, 'ICC', 'loan companies',
     'Loan Companies were merged into Investment and Credit Companies in February 2019. The layer depends on size, as for NBFC-ICC.'),
    ('NBFC-IC', null, 'ICC', null,
     'Investment Companies were merged into Investment and Credit Companies in February 2019. The layer depends on size, as for NBFC-ICC.'),
    ('NBFC-MFI', null, 'MFI', 'NBFC-Micro Finance Institutions',
     'Microfinance institutions. Depends on size: Base Layer below Rs 1,000 crore of assets (non-deposit taking), Middle Layer at or above it.'),
    ('NBFC-Factor', null, 'Factor', 'NBFC-Factors',
     'Factors. Depends on size: Base Layer below Rs 1,000 crore of assets (non-deposit taking), Middle Layer at or above it.'),
    ('NBFC-IFC', '["Middle Layer", "Upper Layer"]', 'IFC', 'infrastructure finance companies',
     'Infrastructure Finance Companies are in the Middle Layer whatever their size, or the Upper Layer when RBI names them.'),
    ('IDF-NBFC', '["Middle Layer", "Upper Layer"]', null, 'infrastructure debt funds|NBFC-IDF',
     'Infrastructure Debt Fund NBFCs are in the Middle Layer whatever their size, or the Upper Layer when RBI names them. The NBFC type questions have no IDF answer, so the type is not read.'),
    ('HFC', '["Middle Layer", "Upper Layer"]', 'HFC', 'housing finance companies',
     'Housing Finance Companies are in the Middle Layer whatever their size, or the Upper Layer when RBI names them.'),
    ('CIC-ND-SI', '["Middle Layer", "Upper Layer"]', 'CIC', 'systemically important core investment companies|CICs-ND-SI',
     'Systemically important Core Investment Companies (registered with RBI) are in the Middle Layer, or the Upper Layer when RBI names them.'),
    ('CIC', '["Middle Layer", "Upper Layer"]', 'CIC', 'core investment companies',
     'Core Investment Companies registered with RBI are in the Middle Layer, or the Upper Layer when RBI names them. A CIC that need not register is not covered by RBI''s directions for CICs.'),
    ('NBFC-P2P', '["Base Layer"]', 'P2P', 'peer to peer lending platforms',
     'Peer to Peer Lending Platforms are in the Base Layer.'),
    ('NBFC-AA', '["Base Layer"]', 'AA', 'account aggregators',
     'Account Aggregators are in the Base Layer.'),
    ('NOFHC', '["Base Layer"]', 'NOFHC', 'non-operative financial holding companies',
     'Non-Operative Financial Holding Companies are in the Base Layer.')
  ) as v(old_name, layers, nbfc_type, also_written, note)
  join entity_type t on t.code = 'NBFC';
