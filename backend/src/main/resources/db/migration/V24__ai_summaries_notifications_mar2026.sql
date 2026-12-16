-- Plain-language summaries, obligations and penalties for 41 more RBI notifications issued since November 28, 2025,
-- written in advance from each document's text on rbi.org.in and tied to its paragraph numbers.
-- They are marked as AI text. Documents an editor wrote up (summary_kind null with a summary) are left alone.
-- Built by tools/ai-summaries/build_ai_migration.py; edit the JSON files there, not this file.
-- md-13355
update document set summary = '["RBI has issued relief for exporters hit by the West Asia crisis, to ease debt servicing and keep viable businesses going.", "Lenders may allow a credit period of up to 450 days on pre-shipment and post-shipment export credit disbursed till June 30, 2026.", "Where goods could not be shipped, packing credit taken on or before March 31, 2026 may be repaid from other legitimate sources, such as domestic sales or another export order.", "The Directions cover scheduled banks, primary, state and central co-operative banks, NBFC factors and All-India Financial Institutions that do export finance.", "They apply immediately."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'New Directions. Allow up to 450 days of export credit disbursed till June 30, 2026, and let packing credit be liquidated from other sources where goods could not be dispatched.', ai_penalties = '[]'::jsonb
 where code = 'md-13355' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'md-13355' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-md-13355-1', '4', 'Note the Directions apply from March 31, 2026', 'The relief applies immediately to banks, co-operative banks, NBFC factors and AIFIs that do export finance.', '4. These Directions shall come into force immediately.', '[]'::jsonb, 'Medium', 1001),
  ('ai-md-13355-2', '6', 'Allow up to 450 days of export credit', 'You may allow a credit period of up to 450 days for pre-shipment and post-shipment export credit disbursed till June 30, 2026.', '6. A RE may permit an enhanced credit period of up to 450 days for pre-shipment and post-shipment export credit disbursed till June 30, 2026.', '["Due: 2026-06-30"]'::jsonb, 'High', 1002),
  ('ai-md-13355-3', '7', 'Allow packing credit to be repaid from other sources', 'Where goods could not be shipped, you may let existing packing credit be repaid from domestic sale proceeds or another export order.', 'a RE may allow liquidation of such facilities from any legitimate alternate sources, including domestic sale proceeds of such goods or substitution of contract with proceeds of another export order.', '[]'::jsonb, 'Medium', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'md-13355'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13310
update document set summary = '["The UN Security Council''s ISIL (Da''esh) and Al-Qaida sanctions committee removed one entry from its list on February 27, 2026.", "The entry removed is Al-Nusrah Front for the People of the Levant, also known as Hay''at Tahrir al-Sham (HTS), so the UN asset freeze, travel ban and arms embargo no longer apply to it.", "All RBI regulated entities, including banks, co-operative banks, NBFCs, ARCs and AIFIs, must act on this under Chapter IX of the KYC Directions and the UAPA Order.", "Any delisting request received must be forwarded electronically to the Joint Secretary (CTCR) at the Ministry of Home Affairs."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Tells regulated entities that the UNSC has delisted one entity, Al-Nusrah Front (HTS), from the ISIL and Al-Qaida sanctions list, and to update screening under the UAPA Order.', ai_penalties = '[]'::jsonb
 where code = 'nt-13310' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13310' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13310-1', '2, 2.1', 'Remove the delisted entry from sanctions screening', 'UN sanctions no longer apply to Al-Nusrah Front for the People of the Levant (HTS); update your screening lists.', 'Therefore, the assets freeze, travel ban and arms embargo set out in paragraph 1 of Security Council resolution 2734 (2024) and adopted under Chapter VII of the Charter of the United Nations, no longer apply to the name set out below', '[]'::jsonb, 'High', 1001),
  ('ai-nt-13310-2', '1', 'Keep no accounts for UNSC listed names', 'Under the KYC Directions and section 51A of UAPA, hold no account in the name of anyone on the UNSC terrorist lists.', 'it does not have any account in the name of individuals / entities appearing in the lists of individuals and entities, suspected of having terrorist links, which are approved by and periodically circulated by the United Nations Security Council (UNSC).', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13310-3', '4', 'Act under Chapter IX and the UAPA Order', 'Take action under Chapter IX of the KYC Directions and follow the UAPA Order of February 02, 2021, as amended on April 22, 2024.', '4. In view of the above, regulated entities are advised to take appropriate action in terms of Chapter IX of the aforementioned Directions and strictly follow the procedure as laid down in the UAPA Order dated February 02, 2021 (amended on April 22, 2024) annexed to the directions.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13310-4', '6', 'Forward delisting requests to MHA', 'Send any delisting request you receive electronically to the Joint Secretary (CTCR), Ministry of Home Affairs.', '6. Further, as per the instructions from the Ministry of Home Affairs (MHA), any request for de-listing received by any regulated entity is to be forwarded electronically to Joint Secretary (CTCR), MHA for consideration.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13310-5', '7', 'Comply carefully with the UNSC update', 'Note the UNSC communication and comply with it carefully.', '7. Regulated entities are advised to take note of the aforementioned UNSC communications and ensure meticulous compliance.', '[]'::jsonb, 'High', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13310'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13311
update document set summary = '["This amends the NBFC Capital Adequacy Directions to clarify what counts in Owned Fund, with immediate effect from March 10, 2026.", "Free reserves in Owned Fund may now include quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Any loss in the current year must be fully deducted from Owned Fund."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 9 (iii) of the NBFC Capital Adequacy Directions so that free reserves include audited or reviewed quarterly profits, net of average dividends, and current year losses are fully deducted.', ai_penalties = '[]'::jsonb
 where code = 'nt-13311' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13311' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13311-1', '4', 'Apply the new Owned Fund rule now', 'Use the revised paragraph 9 (iii) from March 10, 2026.', '4. These Amendment Directions shall come into force from immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13311-2', '5, 9(iii)(a)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in free reserves only if the statutory auditors have done a limited review or audit of that quarter.', '(a) The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13311-3', '5, 9(iii)(b)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', '(b) Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13311-4', '5, 9(iii)', 'Deduct current year losses in full', 'Deduct any loss in the current year fully from Owned Fund.', 'Losses in the current year shall be fully deducted from Owned Fund.', '[]'::jsonb, 'High', 1004)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13311'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13312
update document set summary = '["This amends the NBFC Concentration Risk Management Directions to review the Tier 1 capital used for credit and investment concentration limits, with immediate effect from March 10, 2026.", "Owned Fund and Tier 1 capital now take their meaning from Chapter II of the NBFC Capital Adequacy Directions.", "Before counting fresh capital for concentration limits, an NBFC must get an external auditor''s certificate that the capital was raised and send it to RBI''s Department of Supervision.", "Tier 1 capital for the limits in paragraphs 13 and 14 is based on the latest audited or reviewed financial statements, as defined in paragraph 10 of the Capital Adequacy Directions."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the Owned Fund and Tier 1 capital definitions in the NBFC Concentration Risk Directions and adds paragraphs 14(3) and 14(4) on which statements set Tier 1 capital for concentration limits.', ai_penalties = '[]'::jsonb
 where code = 'nt-13312' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13312' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13312-1', '4', 'Apply the revised Tier 1 capital rules now', 'Use the new definitions for concentration limits from March 10, 2026.', '4. These Amendment Directions shall come into force from immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13312-2', '5(2), 4(8)', 'Get an auditor certificate before counting new capital', 'Obtain an external auditor''s certificate on capital raised and submit it to RBI''s Department of Supervision before counting it for concentration limits.', 'However, for the purpose of concentration norms, the NBFC shall obtain an external auditor''s certificate on completion of the augmentation of capital and submit the same to the Department of Supervision of the RBI before reckoning the additions to capital funds.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13312-3', '5(3), 14(3)', 'Base Tier 1 capital on the latest audited or reviewed statements', 'Work out Tier 1 capital for the limits in paragraphs 13 and 14 from the latest audited or limited review financial statements.', '14(3) The applicable Tier 1 Capital for compliance with the norms stated in paragraphs 13 and 14 above, shall be determined based on the NBFC''s latest available financial statements (audited or subject to limited review).', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13312'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13313
update document set summary = '["This amends the Housing Finance Companies Directions to clarify what counts in Owned Fund, with immediate effect from March 10, 2026.", "Free reserves in Owned Fund may now include quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Any loss in the current year must be fully deducted from Owned Fund.", "An HFC need not deduct a right-of-use asset under Ind AS 116 from Owned Fund if the leased asset is tangible."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the Owned Fund definition in paragraph 10(16) of the HFC Directions so that free reserves include audited or reviewed quarterly profits, net of average dividends, current year losses are fully deducted, and tangible lease right-of-use assets are not deducted.', ai_penalties = '[]'::jsonb
 where code = 'nt-13313' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13313' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13313-1', '4', 'Apply the new Owned Fund rule now', 'Use the revised paragraph 10(16) from March 10, 2026.', '4. These Amendment Directions shall come into force with immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13313-2', '5, 10(16)(i)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in free reserves only if the statutory auditors have done a limited review or audit of that quarter.', '(i) The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13313-3', '5, 10(16)(ii)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', '(ii) Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13313-4', '5, 10(16)', 'Deduct current year losses in full', 'Deduct any loss in the current year fully from Owned Fund.', 'Losses in the current year shall be fully deducted from Owned Fund.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13313-5', '5, 10(16)', 'Keep right-of-use assets on tangible leases in Owned Fund', 'Do not deduct an Ind AS 116 right-of-use asset from Owned Fund where the leased asset is tangible.', 'The HFC shall not be required to deduct a Right-of-Use (ROU) asset (created in terms of Ind AS 116-Leases) from Owned Fund, provided the underlying asset being taken on lease is a tangible asset.', '[]'::jsonb, 'Medium', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13313'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13314
update document set summary = '["This amends the Core Investment Companies Directions to clarify what counts in Owned Fund, with immediate effect from March 10, 2026.", "Free reserves in Owned Fund may now include quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Any loss in the current year must be fully deducted from Owned Fund.", "A CIC need not deduct a right-of-use asset under Ind AS 116 from Owned Fund if the leased asset is tangible."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the owned funds definition in paragraph 11(21) of the CIC Directions so that free reserves include audited or reviewed quarterly profits, net of average dividends, current year losses are fully deducted, and tangible lease right-of-use assets are not deducted.', ai_penalties = '[]'::jsonb
 where code = 'nt-13314' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13314' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13314-1', '4', 'Apply the new Owned Fund rule now', 'Use the revised paragraph 11(21) from March 10, 2026.', '4. These Amendment Directions shall come into force with immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13314-2', '5, 11(21)(i)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in free reserves only if the statutory auditors have done a limited review or audit of that quarter.', 'The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13314-3', '5, 11(21)(ii)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', 'Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13314-4', '5, 11(21)', 'Keep right-of-use assets on tangible leases in Owned Fund', 'Do not deduct an Ind AS 116 right-of-use asset from Owned Fund where the leased asset is tangible.', 'CICs shall not be required to deduct a Right-of-Use (ROU) asset (created in terms of Ind AS 116-Leases) from Owned Fund, provided the underlying asset being taken on lease is a tangible asset.', '[]'::jsonb, 'Medium', 1004)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13314'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13315
update document set summary = '["This amends the Mortgage Guarantee Companies Directions to clarify what counts in Owned Fund, with immediate effect from March 10, 2026.", "Free reserves in Owned Fund may now include quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Any loss in the current year must be fully deducted from Owned Fund.", "An MGC need not deduct a right-of-use asset under Ind AS 116 from Owned Fund if the leased asset is tangible.", "For the concentration norms in paragraphs 41(1) and 41(2), Tier 1 Capital is taken from the latest audited or reviewed financial statements, as defined in paragraph 8(31)."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the owned fund definition in paragraph 8(25) to include audited or reviewed quarterly profits net of average dividends, deduct current year losses and not deduct tangible lease right-of-use assets, and adds paragraphs 41(3) and 41(4) on the Tier 1 Capital used for concentration norms.', ai_penalties = '[]'::jsonb
 where code = 'nt-13315' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13315' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13315-1', '4', 'Apply the new Owned Fund rule now', 'Use the revised paragraph 8(25) from March 10, 2026.', '4. These Amendment Directions shall come into force with immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13315-2', '5(1), 8(25)(i)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in free reserves only if the statutory auditors have done a limited review or audit of that quarter.', 'The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13315-3', '5(1), 8(25)(ii)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', 'Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13315-4', '5(1), 8(25)', 'Deduct current year losses in full', 'Deduct any loss in the current year fully from Owned Fund.', 'Losses in the current year shall be fully deducted from Owned Fund.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13315-5', '5(1), 8(25)', 'Keep right-of-use assets on tangible leases in Owned Fund', 'Do not deduct an Ind AS 116 right-of-use asset from Owned Fund where the leased asset is tangible.', 'A MGC shall not be required to deduct a Right-of-Use (ROU) asset (created in terms of Ind AS 116-Leases) from Owned Fund, provided the underlying asset being taken on lease is a tangible asset.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13315-6', '5(2), 41(3)', 'Use latest financials for Tier 1 in concentration norms', 'Work out the Tier 1 Capital used for the credit and investment concentration limits from the latest audited or limited reviewed financial statements.', '41(3) The applicable Tier 1 Capital for compliance with the norms stated in sub-paragraphs 41(1) and 41(2) above, shall be determined based on the MGC’s latest available financial statements (audited or subject to limited review).', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13315-7', '5(2), 41(4)', 'Use the paragraph 8(31) Tier 1 definition', 'Read Tier 1 Capital in the concentration norms as defined in paragraph 8(31).', '41(4) The term “Tier 1 Capital” in this context shall be as defined in paragraph 8(31) of the Master Directions.', '[]'::jsonb, 'Medium', 1007)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13315'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13316
update document set summary = '["This amends the Asset Reconstruction Companies Directions to clarify what counts in Owned Fund, with immediate effect from March 10, 2026.", "Free reserves in Owned Fund may now include quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Any loss in the current year must be fully deducted from Owned Fund."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 4(11)(i)(c) of the ARC Directions so that free reserves in Owned Fund, excluding revaluation reserve, include audited or reviewed quarterly profits net of average dividends, and current year losses are fully deducted.', ai_penalties = '[]'::jsonb
 where code = 'nt-13316' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13316' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13316-1', '4', 'Apply the new Owned Fund rule now', 'Use the revised paragraph 4(11)(i)(c) from March 10, 2026.', '4. These Amendment Directions shall come into force with immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13316-2', '5, 4(11)(i)(c)(i)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in free reserves only if the statutory auditors have done a limited review or audit of that quarter.', 'The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13316-3', '5, 4(11)(i)(c)(ii)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', 'Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13316-4', '5, 4(11)(i)(c)', 'Deduct current year losses in full', 'Deduct any loss in the current year fully from Owned Fund.', 'Losses in the current year shall be fully deducted from Owned Fund', '[]'::jsonb, 'High', 1004)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13316'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13317
update document set summary = '["This amends the Standalone Primary Dealers Directions to clarify what counts in Tier 1 capital, with immediate effect from March 10, 2026.", "Tier 1 capital is paid-up capital, statutory reserves and other disclosed free reserves, now including quarterly profits.", "Quarterly profits count only if the statutory auditors carry out a limited review or audit of the quarter''s financial statements.", "Eligible profit is net profit to date less a quarter of the average dividend of the last three years for each quarter elapsed (EPt = NPt minus 0.25 times D times t).", "Current year losses are fully deducted, along with investment in subsidiaries, intangible assets, deferred tax asset and losses brought forward.", "For the exposure norms in paragraphs 159(1) to 159(6), Tier 1 Capital is taken from the latest audited or reviewed financial statements, as defined in paragraph 9(6)."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the Tier 1 capital definition in paragraph 9(6) to include audited or reviewed quarterly profits net of average dividends, and adds paragraphs 159(7) and 159(8) on the Tier 1 Capital used for exposure norms.', ai_penalties = '[]'::jsonb
 where code = 'nt-13317' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13317' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13317-1', '4', 'Apply the new Tier 1 capital rule now', 'Use the revised paragraph 9(6) and new paragraphs 159(7) and 159(8) from March 10, 2026.', '4. These Amendment Directions shall come into force with immediate effect.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13317-2', '5(1), 9(6)(i)', 'Count quarterly profits only after auditor review', 'Include quarterly profits in Tier 1 capital only if the statutory auditors have done a limited review or audit of that quarter.', 'The financial statements shall be subjected to limited review / audit on a quarterly basis by the statutory auditors.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13317-3', '5(1), 9(6)(ii)', 'Reduce quarterly profits by average dividend', 'Cut the quarterly profit counted by the average dividend of the last three years, using the formula EPt = NPt minus 0.25 times D times t.', 'Such profits shall be reduced by average dividend paid in the last three years', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13317-4', '5(1), 9(6)', 'Deduct current year losses in full', 'Deduct any loss in the current year fully from Tier 1 capital.', 'Losses in the current year shall be fully deducted from Tier 1 capital.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13317-5', '5(1), 9(6)', 'Make the listed deductions from Tier 1 capital', 'Deduct investment in subsidiaries where applicable, intangible assets, current period losses, deferred tax asset and losses brought forward.', 'Investment in subsidiaries (where applicable), intangible assets, losses in current accounting period, deferred tax asset and losses brought forward from previous accounting periods shall be deducted from the Tier 1 capital.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13317-6', '5(2), 159(7)', 'Use latest financials for Tier 1 in exposure norms', 'Work out the Tier 1 Capital used for the exposure norms from the latest audited or limited reviewed financial statements.', '159(7) The applicable Tier 1 Capital for compliance with the norms stated in sub-paragraphs 159(1) to 159(6) above, shall be determined based on the SPD’s latest available financial statements (audited or subject to limited review).', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13317-7', '5(2), 159(8)', 'Use the paragraph 9(6) Tier 1 definition', 'Read Tier 1 Capital in the exposure norms as defined in paragraph 9(6).', '159(8) In this context, the term “Tier 1 Capital” shall be as defined in paragraph 9(6) of the Master Directions.', '[]'::jsonb, 'Medium', 1007)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13317'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13318
update document set summary = '["This amends paragraph 13 of the guidelines on wholly owned subsidiaries set up in India by banks from abroad, on declaring dividends.", "A wholly owned subsidiary may declare dividend like domestic banks, now under the 2026 Directions on declaration of dividends and remittance of profit.", "Dividends may be repatriated as per the provisions of FEMA 1999.", "The change applies from financial year 2026-27."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Paragraph 13 now points to the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2026 in place of the 2025 Directions.', ai_penalties = '[]'::jsonb
 where code = 'nt-13318' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13318' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13318-1', '3, 4', 'Follow the 2026 dividend directions from FY 2026-27', 'Declare dividends from the wholly owned subsidiary under the criteria of the 2026 dividend and profit remittance Directions from financial year 2026-27.', '4. The above amendments shall come into effect from Financial Year (FY) 2026-27.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13318-2', '13', 'Repatriate dividends under FEMA', 'Send dividends abroad only as the provisions of FEMA 1999 allow.', 'which may be repatriated as per the provisions of FEMA 1999.', '[]'::jsonb, 'Medium', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13318'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13320
update document set summary = '["RBI repeals the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2025 with effect from financial year 2026-27.", "They are replaced by the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2026, issued on March 10, 2026, from FY 2026-27.", "Anything done or started under the repealed Directions stays governed by them.", "Approvals and acknowledgments granted under the repealed Directions are treated as governed by the new rules.", "Rights, liabilities, penalties and proceedings under the repealed Directions are not affected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Repeals the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2025 from FY 2026-27, replacing them with the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13320' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13320' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13320-1', '1', 'Stop applying the repealed dividend directions from FY 2026-27', 'From financial year 2026-27, stop using the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2025 and follow the Prudential Norms on Declaration of Dividends and Remittance of Profit Directions, 2026.', 'with effect from FY 2026-27.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13320-2', '2', 'Keep earlier actions under the old directions', 'Treat actions already taken or started under the repealed Directions as governed by them.', 'Notwithstanding such repeal, any action taken or purported to have been taken, or initiated under the repealed Directions shall continue to be governed by the provisions thereof.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13320-3', '2', 'Carry over earlier approvals', 'Treat approvals and acknowledgments granted under the repealed Directions as continuing.', 'All approvals or acknowledgments granted under these repealed Directions shall be deemed as governed by these Directions.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13320'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13322
update document set summary = '["RBI repeals the Prudential Norms on Declaration of Dividends Directions, 2025 with effect from financial year 2026-27.", "They are replaced by the Prudential Norms on Declaration of Dividends Directions, 2026, issued on March 10, 2026, from FY 2026-27.", "Anything done or started under the repealed Directions stays governed by them.", "Approvals and acknowledgments granted under the repealed Directions are treated as governed by the new rules.", "Rights, liabilities, penalties and proceedings under the repealed Directions are not affected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Repeals the Prudential Norms on Declaration of Dividends Directions, 2025 from FY 2026-27, replacing them with the Prudential Norms on Declaration of Dividends Directions, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13322' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13322' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13322-1', '1', 'Stop applying the repealed dividend directions from FY 2026-27', 'From financial year 2026-27, stop using the Prudential Norms on Declaration of Dividends Directions, 2025 and follow the Prudential Norms on Declaration of Dividends Directions, 2026.', 'with effect from FY 2026-27.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13322-2', '2', 'Keep earlier actions under the old directions', 'Treat actions already taken or started under the repealed Directions as governed by them.', 'Notwithstanding such repeal, any action taken or purported to have been taken, or initiated under the repealed Directions shall continue to be governed by the provisions thereof.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13322-3', '2', 'Carry over earlier approvals', 'Treat approvals and acknowledgments granted under the repealed Directions as continuing.', 'All approvals or acknowledgments granted under these repealed Directions shall be deemed as governed by these Directions.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13322'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13323
update document set summary = '["RBI repeals the Prudential Norms on Declaration of Dividends Directions, 2025 with effect from financial year 2026-27.", "They are replaced by the Prudential Norms on Declaration of Dividends Directions, 2026, issued on March 10, 2026, from FY 2026-27.", "Anything done or started under the repealed Directions stays governed by them.", "Approvals and acknowledgments granted under the repealed Directions are treated as governed by the new rules.", "Rights, liabilities, penalties and proceedings under the repealed Directions are not affected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Repeals the Prudential Norms on Declaration of Dividends Directions, 2025 from FY 2026-27, replacing them with the Prudential Norms on Declaration of Dividends Directions, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13323' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13323' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13323-1', '1', 'Stop applying the repealed dividend directions from FY 2026-27', 'From financial year 2026-27, stop using the Prudential Norms on Declaration of Dividends Directions, 2025 and follow the Prudential Norms on Declaration of Dividends Directions, 2026.', 'with effect from FY 2026-27.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13323-2', '2', 'Keep earlier actions under the old directions', 'Treat actions already taken or started under the repealed Directions as governed by them.', 'Notwithstanding such repeal, any action taken or purported to have been taken, or initiated under the repealed Directions shall continue to be governed by the provisions thereof.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13323-3', '2', 'Carry over earlier approvals', 'Treat approvals and acknowledgments granted under the repealed Directions as continuing.', 'All approvals or acknowledgments granted under these repealed Directions shall be deemed as governed by these Directions.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13323'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13325
update document set summary = '["RBI repeals the Prudential Norms on Declaration of Dividends Directions, 2025 with effect from financial year 2026-27.", "They are replaced by the Prudential Norms on Declaration of Dividends Directions, 2026, issued on March 10, 2026, from FY 2026-27.", "Anything done or started under the repealed Directions stays governed by them.", "Approvals and acknowledgments granted under the repealed Directions are treated as governed by the new rules.", "Rights, liabilities, penalties and proceedings under the repealed Directions are not affected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Repeals the Prudential Norms on Declaration of Dividends Directions, 2025 from FY 2026-27, replacing them with the Prudential Norms on Declaration of Dividends Directions, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13325' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13325' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13325-1', '1', 'Stop applying the repealed dividend directions from FY 2026-27', 'From financial year 2026-27, stop using the Prudential Norms on Declaration of Dividends Directions, 2025 and follow the Prudential Norms on Declaration of Dividends Directions, 2026.', 'with effect from FY 2026-27.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13325-2', '2', 'Keep earlier actions under the old directions', 'Treat actions already taken or started under the repealed Directions as governed by them.', 'Notwithstanding such repeal, any action taken or purported to have been taken, or initiated under the repealed Directions shall continue to be governed by the provisions thereof.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13325-3', '2', 'Carry over earlier approvals', 'Treat approvals and acknowledgments granted under the repealed Directions as continuing.', 'All approvals or acknowledgments granted under these repealed Directions shall be deemed as governed by these Directions.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13325'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13326
update document set summary = '["This third amendment to the bank Capital Adequacy Directions clarifies the counterparty credit risk (CCR) rules in paragraph 85 and largely aligns them with international standards, from March 10, 2026.", "On a consolidated basis, a bank must include CCR exposures of all entities that Section B of Chapter II requires to be consolidated.", "Table 16 of add-on factors for market-related off-balance sheet items is replaced, and the new factors apply to all outstanding CCR exposures.", "For contracts reset to zero market value on set dates, residual maturity runs to the next reset date, with a 0.50 per cent floor for interest rate contracts over one year.", "A bank that is a clearing member of SEBI-recognised exchanges in equity and commodity derivatives must keep a CCR capital charge, and only then uses the equity, precious metal and other commodity add-ons.", "A 2 per cent risk weight applies to trade exposure to a qualifying central counterparty (QCCP), including where the bank must reimburse clients if the QCCP defaults.", "No capital is needed for client trades the bank need not reimburse, if it holds an independent, written, reasoned legal opinion that it is protected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Inserts a consolidation note in paragraph 85(1), substitutes Table 16 and note (b) and adds notes (e) to (g) in paragraph 85(2), and substitutes sub-paragraph (a) of paragraph 85(6)(i) on QCCP trade exposures.', ai_penalties = '[]'::jsonb
 where code = 'nt-13326' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13326' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13326-1', '3(ii)', 'Apply the CCR changes from March 10, 2026', 'Use the amended paragraph 85 from the date of issue.', '(ii) These Amendment Directions shall come into effect from the date of issue.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13326-2', '4.1, 85(1)', 'Include all consolidated entities'' CCR exposures', 'For consolidated capital, include CCR exposures of every entity that must be consolidated under Section B of Chapter II.', 'Note: For computation of capital requirement on a consolidated basis, a bank shall include CCR exposures of all entities required to be consolidated in terms of Section B ‘Scope of application of capital adequacy framework’ under Chapter II of these Directions.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13326-3', '4.2, 4.4, 85(2)(e)', 'Use the new Table 16 add-ons for all CCR exposures', 'Recompute potential future exposure with the substituted Table 16 add-on factors for every outstanding CCR exposure.', '(e) Add-on factors as per Table 16 shall be applicable to all outstanding CCR exposures.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13326-4', '4.3, 85(2)(b)', 'Set residual maturity to the next reset date', 'For contracts reset to zero market value on set payment dates, use the time to the next reset date as residual maturity.', 'For contracts that are structured to settle outstanding exposure following specified payment dates and where the terms are reset such that the market value of the contract is zero on these specified dates, the residual maturity shall be set equal to the time until the next reset date.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13326-5', '4.3, 85(2)(b)', 'Apply the 0.50 per cent add-on floor', 'For such interest rate contracts with more than one year left, use an add-on of at least 0.50 per cent.', 'However, in the case of interest rate contracts which have residual maturities of more than one year and meet the above criteria, the add-on factor shall be subject to a floor of 0.50 per cent.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13326-6', '4.4, 85(2)(f)', 'Hold CCR capital as an exchange clearing member', 'If the bank clears equity or commodity derivatives on SEBI-recognised exchanges, compute and keep a CCR capital charge under paragraph 85.', '(f) A bank acting as a clearing member of SEBI-recognised stock exchanges in the equity derivatives and commodity derivatives segments shall compute and maintain capital charge for CCR, in terms of paragraph 85 of these Directions.', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13326-7', '4.4, 85(2)(g)', 'Classify precious metals correctly', 'Treat silver, platinum and palladium as precious metals in Table 16.', '(g) In Table 16, ‘Precious Metals’ include Silver, Platinum and Palladium.', '[]'::jsonb, 'Low', 1007),
  ('ai-nt-13326-8', '4.5, 85(6)(i)(a)', 'Apply 2 per cent risk weight to own QCCP trades', 'Risk weight trade exposure to a QCCP for own OTC derivatives, exchange traded derivatives and SFTs at 2 per cent.', '(a) Where a bank acts as a clearing member of a QCCP for its own purposes, a risk weight of 2 per cent shall be applied to the bank’s trade exposure to the QCCP in respect of OTC derivatives transactions, exchange traded derivatives transactions, and SFTs.', '[]'::jsonb, 'High', 1008),
  ('ai-nt-13326-9', '4.5, 85(6)(i)(a)', 'Apply 2 per cent where clients must be reimbursed', 'Use the 2 per cent risk weight on client-related QCCP exposure where the bank must reimburse clients if the QCCP defaults.', 'Where the clearing member (bank) offers clearing services to clients, the 2 per cent risk weight also applies to the clearing member’s (bank) trade exposure to the QCCP that arises in cases where the clearing member (bank) is obligated to reimburse the client for any losses on such transactions in the event that the QCCP defaults.', '[]'::jsonb, 'High', 1009),
  ('ai-nt-13326-10', '4.5, 85(6)(i)(a)', 'Keep a legal opinion to skip capital on client trades', 'Hold no capital for client QCCP trades the bank need not reimburse only if it keeps an independent, written, reasoned legal opinion that it is protected.', 'Provided that, a clearing member (bank) is not required to maintain capital for such transactions, for the trade exposure to the QCCP, if it is not obligated to reimburse the client for such losses, provided the bank obtains and maintains an independent, written, and reasoned legal opinion that it is protected from any such liability in case of QCCP defaults', '[]'::jsonb, 'Medium', 1010)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13326'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13329
update document set summary = '["This third amendment to the Capital Adequacy Directions clarifies the counterparty credit risk (CCR) rules in paragraph 75 and largely aligns them with international standards, from March 10, 2026.", "Table 14 of add-on factors for market-related off-balance sheet items is replaced, and the new factors apply to all outstanding CCR exposures.", "For contracts reset to zero market value on set dates, residual maturity runs to the next reset date, with a 0.50 per cent floor for interest rate contracts over one year.", "A bank that is a clearing member of SEBI-recognised exchanges in equity and commodity derivatives must keep a CCR capital charge, and only then uses the equity, precious metal and other commodity add-ons.", "A 2 per cent risk weight applies to trade exposure to a qualifying central counterparty (QCCP), including where the bank must reimburse clients if the QCCP defaults.", "No capital is needed for client trades the bank need not reimburse, if it holds an independent, written, reasoned legal opinion that it is protected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Substitutes Table 14 and note (b) and adds notes (e) to (g) in paragraph 75(2), and substitutes sub-paragraph (a) of paragraph 75(5)(i) on QCCP trade exposures.', ai_penalties = '[]'::jsonb
 where code = 'nt-13329' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13329' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13329-1', '3(ii)', 'Apply the CCR changes from March 10, 2026', 'Use the amended paragraph 75 from the date of issue.', '(ii) These Amendment Directions shall come into effect from the date of issue.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13329-2', '4.1, 4.3, 75(2)(e)', 'Use the new Table 14 add-ons for all CCR exposures', 'Recompute potential future exposure with the substituted Table 14 add-on factors for every outstanding CCR exposure.', '(e) Add-on factors as per Table 14 shall be applicable to all outstanding CCR exposures.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13329-3', '4.2, 75(2)(b)', 'Set residual maturity to the next reset date', 'For contracts reset to zero market value on set payment dates, use the time to the next reset date as residual maturity.', 'For contracts that are structured to settle outstanding exposure following specified payment dates and where the terms are reset such that the market value of the contract is zero on these specified dates, the residual maturity shall be set equal to the time until the next reset date.', '[]'::jsonb, 'Medium', 1003),
  ('ai-nt-13329-4', '4.2, 75(2)(b)', 'Apply the 0.50 per cent add-on floor', 'For such interest rate contracts with more than one year left, use an add-on of at least 0.50 per cent.', 'However, in the case of interest rate contracts which have residual maturities of more than one year and meet the above criteria, the add-on factor shall be subject to a floor of 0.50 per cent.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13329-5', '4.3, 75(2)(f)', 'Hold CCR capital as an exchange clearing member', 'If the bank clears equity or commodity derivatives on SEBI-recognised exchanges, compute and keep a CCR capital charge under paragraph 75.', '(f) A bank acting as a clearing member of SEBI-recognised stock exchanges in the equity derivatives and commodity derivatives segments shall compute and maintain capital charge for CCR, in terms of paragraph 75 of these Directions.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13329-6', '4.3, 75(2)(g)', 'Classify precious metals correctly', 'Treat silver, platinum and palladium as precious metals in Table 14.', '(g) In Table 14, ‘Precious Metals’ include Silver, Platinum and Palladium.', '[]'::jsonb, 'Low', 1006),
  ('ai-nt-13329-7', '4.4, 75(5)(i)(a)', 'Apply 2 per cent risk weight to own QCCP trades', 'Risk weight trade exposure to a QCCP for own OTC derivatives, exchange traded derivatives and SFTs at 2 per cent.', '(a) Where a bank acts as a clearing member of a QCCP for its own purposes, a risk weight of 2 per cent shall be applied to the bank’s trade exposure to the QCCP in respect of OTC derivatives transactions, exchange traded derivatives transactions, and SFTs.', '[]'::jsonb, 'High', 1007),
  ('ai-nt-13329-8', '4.4, 75(5)(i)(a)', 'Apply 2 per cent where clients must be reimbursed', 'Use the 2 per cent risk weight on client-related QCCP exposure where the bank must reimburse clients if the QCCP defaults.', 'Where the clearing member (bank) offers clearing services to clients, the 2 per cent risk weight also applies to the clearing member’s (bank) trade exposure to the QCCP that arises in cases where the clearing member (bank) is obligated to reimburse the client for any losses on such transactions in the event that the QCCP defaults.', '[]'::jsonb, 'High', 1008),
  ('ai-nt-13329-9', '4.4, 75(5)(i)(a)', 'Keep a legal opinion to skip capital on client trades', 'Hold no capital for client QCCP trades the bank need not reimburse only if it keeps an independent, written, reasoned legal opinion that it is protected.', 'Provided that, a clearing member (bank) is not required to maintain capital for such transactions, for the trade exposure to the QCCP, if it is not obligated to reimburse the client for such losses, provided the bank obtains and maintains an independent, written, and reasoned legal opinion that it is protected from any such liability in case of QCCP defaults', '[]'::jsonb, 'Medium', 1009)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13329'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13330
update document set summary = '["This amendment to the Capital Adequacy Directions clarifies the counterparty credit risk (CCR) rules in paragraph 52 and largely aligns them with international standards, from March 10, 2026.", "Table 10 of add-on factors is replaced and now covers exchange rate contracts and gold only: 1 per cent up to one year, 5 per cent over one to five years and 7.5 per cent over five years.", "The Table 10 add-on factors apply to all outstanding CCR exposures.", "A 2 per cent risk weight applies to trade exposure to a qualifying central counterparty (QCCP), including where the bank must reimburse clients if the QCCP defaults.", "No capital is needed for client trades the bank need not reimburse, if it holds an independent, written, reasoned legal opinion that it is protected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Substitutes Table 10 and adds note (d) in paragraph 52(2), and substitutes sub-paragraph (a) of paragraph 52(5)(i) on QCCP trade exposures.', ai_penalties = '[]'::jsonb
 where code = 'nt-13330' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13330' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13330-1', '3(ii)', 'Apply the CCR changes from March 10, 2026', 'Use the amended paragraph 52 from the date of issue.', '(ii) These Amendment Directions shall come into effect from the date of issue.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13330-2', '4.1, 4.2, 52(2)(d)', 'Use the new Table 10 add-ons for all CCR exposures', 'Recompute potential future exposure with the substituted Table 10 add-on factors for every outstanding CCR exposure.', '(d) Add-on factors as per Table 10 shall be applicable to all outstanding CCR exposures.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13330-3', '4.3, 52(5)(i)(a)', 'Apply 2 per cent risk weight to own QCCP trades', 'Risk weight trade exposure to a QCCP for own OTC derivatives, exchange traded derivatives and SFTs at 2 per cent.', '(a) Where a bank acts as a clearing member of a QCCP for its own purposes, a risk weight of 2 per cent shall be applied to the bank’s trade exposure to the QCCP in respect of OTC derivatives transactions, exchange traded derivatives transactions, and SFTs.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13330-4', '4.3, 52(5)(i)(a)', 'Apply 2 per cent where clients must be reimbursed', 'Use the 2 per cent risk weight on client-related QCCP exposure where the bank must reimburse clients if the QCCP defaults.', 'Where the clearing member (bank) offers clearing services to clients, the 2 per cent risk weight also applies to the clearing member’s (bank) trade exposure to the QCCP that arises in cases where the clearing member (bank) is obligated to reimburse the client for any losses on such transactions in the event that the QCCP defaults.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13330-5', '4.3, 52(5)(i)(a)', 'Keep a legal opinion to skip capital on client trades', 'Hold no capital for client QCCP trades the bank need not reimburse only if it keeps an independent, written, reasoned legal opinion that it is protected.', 'Provided that, a clearing member (bank) is not required to maintain capital for such transactions, for the trade exposure to the QCCP, if it is not obligated to reimburse the client for such losses, provided the bank obtains and maintains an independent, written, and reasoned legal opinion that it is protected from any such liability in case of QCCP defaults', '[]'::jsonb, 'Medium', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13330'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13331
update document set summary = '["This second amendment to the AIFI Capital Adequacy Directions clarifies the counterparty credit risk (CCR) rules in paragraph 77 and largely aligns them with international standards, from March 10, 2026.", "On a consolidated basis, an AIFI must include CCR exposures of all entities that Section B of Chapter II requires to be consolidated.", "Table 13 of add-on factors for market-related off-balance sheet items is replaced, and the new factors apply to all outstanding CCR exposures.", "For contracts reset to zero market value on set dates, residual maturity runs to the next reset date, with a 0.50 per cent floor for interest rate contracts over one year.", "An AIFI that is a clearing member of SEBI-recognised exchanges in equity and commodity derivatives must keep a CCR capital charge.", "A 2 per cent risk weight applies to trade exposure to a qualifying central counterparty (QCCP), including where the AIFI must reimburse clients if the QCCP defaults.", "No capital is needed for client trades the AIFI need not reimburse, if it holds an independent, written, reasoned legal opinion that it is protected."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Inserts a consolidation note in paragraph 77(1), substitutes Table 13 and note (b) and adds notes (e) to (g) in paragraph 77(2), and substitutes sub-paragraph (a) of paragraph 77(6)(i) on QCCP trade exposures.', ai_penalties = '[]'::jsonb
 where code = 'nt-13331' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13331' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13331-1', '3(ii)', 'Apply the CCR changes from March 10, 2026', 'Use the amended paragraph 77 from the date of issue.', '(ii) These Amendment Directions shall come into effect from the date of issue.', '["Due: March 10, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13331-2', '4.1, 77(1)', 'Include all consolidated entities'' CCR exposures', 'For consolidated capital, include CCR exposures of every entity that must be consolidated under Section B of Chapter II.', 'Note: For computation of capital requirement on a consolidated basis, an AIFI shall include CCR exposures of all entities required to be consolidated in terms of Section B ‘Scope of application of capital adequacy framework’ under Chapter II of these Directions.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13331-3', '4.2, 4.4, 77(2)(e)', 'Use the new Table 13 add-ons for all CCR exposures', 'Recompute potential future exposure with the substituted Table 13 add-on factors for every outstanding CCR exposure.', '(e) Add-on factors as per Table 13 shall be applicable to all outstanding CCR exposures.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13331-4', '4.3, 77(2)(b)', 'Set residual maturity to the next reset date', 'For contracts reset to zero market value on set payment dates, use the time to the next reset date as residual maturity.', 'For contracts that are structured to settle outstanding exposure following specified payment dates and where the terms are reset such that the market value of the contract is zero on these specified dates, the residual maturity shall be set equal to the time until the next reset date.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13331-5', '4.3, 77(2)(b)', 'Apply the 0.50 per cent add-on floor', 'For such interest rate contracts with more than one year left, use an add-on of at least 0.50 per cent.', 'However, in the case of interest rate contracts which have residual maturities of more than one year and meet the above criteria, the add-on factor is subject to a floor of 0.50 per cent.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13331-6', '4.4, 77(2)(f)', 'Hold CCR capital as an exchange clearing member', 'If the AIFI clears equity or commodity derivatives on SEBI-recognised exchanges, compute and keep a CCR capital charge under paragraph 77.', '(f) An AIFI acting as a clearing member of SEBI-recognised stock exchanges in the equity derivatives and commodity derivatives segments shall compute and maintain capital charge for CCR, in terms of paragraph 77 of these Directions.', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13331-7', '4.4, 77(2)(g)', 'Classify precious metals correctly', 'Treat silver, platinum and palladium as precious metals in Table 13.', '(g) In Table 13, ‘Precious Metals’ include Silver, Platinum and Palladium.', '[]'::jsonb, 'Low', 1007),
  ('ai-nt-13331-8', '4.5, 77(6)(i)(a)', 'Apply 2 per cent risk weight to own QCCP trades', 'Risk weight trade exposure to a QCCP for own OTC derivatives, exchange traded derivatives and SFTs at 2 per cent.', '(a) Where an AIFI acts as a clearing member of a QCCP for its own purposes, a risk weight of 2 per cent shall be applied to the AIFI’s trade exposure to the QCCP in respect of OTC derivatives transactions, exchange traded derivatives transactions, and SFTs.', '[]'::jsonb, 'High', 1008),
  ('ai-nt-13331-9', '4.5, 77(6)(i)(a)', 'Apply 2 per cent where clients must be reimbursed', 'Use the 2 per cent risk weight on client-related QCCP exposure where the AIFI must reimburse clients if the QCCP defaults.', 'Where the clearing member (AIFI) offers clearing services to clients, the 2 per cent risk weight also applies to the clearing member''s (AIFI) trade exposure to the QCCP in cases where the clearing member (AIFI) is obligated to reimburse the client for any losses on such transactions in the event that the QCCP defaults.', '[]'::jsonb, 'High', 1009),
  ('ai-nt-13331-10', '4.5, 77(6)(i)(a)', 'Keep a legal opinion to skip capital on client trades', 'Hold no capital for client QCCP trades the AIFI need not reimburse only if it keeps an independent, written, and reasoned legal opinion that it is protected.', 'Provided that, a clearing member (AIFI) is not required to maintain capital for such transactions, for the trade exposure to the QCCP, if it is not obligated to reimburse the client for such losses, provided the AIFI obtains and maintains an independent, written, and reasoned legal opinion that it is protected from any such liability in case of QCCP defaults', '[]'::jsonb, 'Medium', 1010)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13331'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13332
update document set summary = '["The UN Security Council''s 1988 (2011) committee amended 22 entries on its Taliban Sanctions List, as announced in press release SC/16313 of March 10, 2026.", "The changed entries stay subject to the UN asset freeze, travel ban and arms embargo, and the amendments are marked in the Annex to RBI''s notice.", "All RBI regulated entities, including banks, co-operative banks, NBFCs, ARCs and AIFIs, must update their screening and act under Chapter IX of the KYC Directions and the UAPA Order.", "Any delisting request received must be forwarded electronically to the Joint Secretary (CTCR) at the Ministry of Home Affairs.", "Those seeking removal from the Taliban list can apply to the UN Focal Point for Delisting or through their State of residence or nationality."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Tells regulated entities that the UNSC has amended 22 entries on the Taliban Sanctions List, and to update screening under the UAPA Order.', ai_penalties = '[]'::jsonb
 where code = 'nt-13332' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13332' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13332-1', '2, 2.1', 'Update the 22 amended Taliban list entries', 'Bring your sanctions screening in line with the 22 amended entries shown in the Annex.', 'the Security Council Committee established and maintained pursuant to Security Council resolution 1988 (2011) has enacted amendments to the ''Taliban Sanctions List'', which includes names of individuals and entities associated with the Taliban.', '[]'::jsonb, 'High', 1001),
  ('ai-nt-13332-2', '1', 'Keep no accounts for UNSC listed names', 'Under the KYC Directions and section 51A of UAPA, hold no account in the name of anyone on the UNSC terrorist lists.', 'it does not have any account in the name of individuals / entities appearing in the lists of individuals and entities, suspected of having terrorist links, which are approved by and periodically circulated by the United Nations Security Council (UNSC).', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13332-3', '4', 'Act under Chapter IX and the UAPA Order', 'Take action under Chapter IX of the KYC Directions and follow the UAPA Order of February 02, 2021, as amended on April 22, 2024.', '4. In view of the above, regulated entities are advised to take appropriate action in terms of Chapter IX of the aforementioned Directions of RBI and strictly follow the procedure as laid down in the UAPA Order dated February 02, 2021 (amended on April 22, 2024) annexed to the directions.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13332-4', '6', 'Forward delisting requests to MHA', 'Send any delisting request you receive electronically to the Joint Secretary (CTCR), Ministry of Home Affairs.', '6. Further, as per the instructions from the Ministry of Home Affairs (MHA), any request for de-listing received by any bank, stock exchanges/ depositories, intermediaries regulated by SEBI and Insurance companies is to be forwarded electronically to Joint Secretary (CTCR), MHA for consideration.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13332-5', '7', 'Comply carefully with the UNSC update', 'Note the UNSC communication and comply with it carefully.', '7. Regulated entities are advised to take note of the aforementioned UNSC communications and ensure meticulous compliance.', '[]'::jsonb, 'High', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13332'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13333
update document set summary = '["This amends the scheduled bank Financial Statements Directions after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(14)(vii) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(14)(vii) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13333' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13333' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13333-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(14)(vii) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13333-2', '3, 10(14)(vii)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'A bank shall disclose in the annual report that ‘deposit insurance premium as applicable was paid to DICGC within the prescribed timelines’.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13333-3', '3, 10(14)(vii)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13333'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13334
update document set summary = '["This amends the Financial Statements Directions for these banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(14)(vii) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(14)(vii) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13334' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13334' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13334-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(14)(vii) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13334-2', '3, 10(14)(vii)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'A bank shall disclose in the annual report that ‘deposit insurance premium as applicable was paid to DICGC within the prescribed timelines’.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13334-3', '3, 10(14)(vii)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13334'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13335
update document set summary = '["This amends the Financial Statements Directions for these rural banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(11)(vi) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(11)(vi) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13335' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13335' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13335-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(11)(vi) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13335-2', '3, 10(11)(vi)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'A bank shall disclose in the annual report that ‘deposit insurance premium as applicable was paid to DICGC within the prescribed timelines’.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13335-3', '3, 10(11)(vi)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13335'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13336
update document set summary = '["This amends the Financial Statements Directions for these banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(12)(vi) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(12)(vi) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13336' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13336' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13336-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(12)(vi) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13336-2', '3, 10(12)(vi)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'A bank shall disclose in the annual report that ‘deposit insurance premium as applicable was paid to DICGC within the prescribed timelines’.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13336-3', '3, 10(12)(vi)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13336'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13337
update document set summary = '["RBI has amended the FEMA Export and Import of Currency Regulations, 2015 by inserting an Annex with the Currency Declaration Form (CDF) under Regulation 6.", "The change took effect on publication in the Official Gazette on February 24, 2026.", "Passengers need not fill the CDF if foreign exchange brought in as currency notes, bank notes or travellers'' cheques is up to US$ 10,000, and foreign currency notes are up to US$ 5,000, or equivalent.", "Passengers should show the CDF to an authorised dealer bank or money changer when converting foreign exchange into rupees or back.", "Visitors who do not encash all declared foreign exchange should keep the CDF to show Customs when leaving, so they can take the unused balance out.", "The form has a passenger declaration, a Customs certificate and a space for bank or money changer endorsements of encashment."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Inserts an Annex with the Currency Declaration Form, its instructions for passengers and the endorsement table, after the existing regulations.', ai_penalties = '[]'::jsonb
 where code = 'nt-13337' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13337' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13337-1', '2, Annex 2', 'Use the CDF when converting a passenger''s foreign exchange', 'Authorised dealer banks and money changers should see the passenger''s CDF when converting foreign exchange into rupees or back, and endorse encashment on it.', '2. Passengers are advised to produce this form to a bank authorised to deal in foreign exchange or money changer at the time of conversion of foreign exchange into Indian rupees or reconversion of rupees into foreign exchange.', '[]'::jsonb, 'Medium', 1001),
  ('ai-nt-13337-2', '2, Annex 1', 'Know when the CDF is not needed', 'No CDF is needed up to US$ 10,000 in aggregate foreign exchange and US$ 5,000 in foreign currency notes, or equivalent.', '1. This form need not be completed in cases where the aggregate value of the foreign exchange brought in by the passenger in the form of currency notes, bank notes, or travellers’ cheques does not exceed U.S.$ 10,000/- or its equivalent and/or the value of foreign currency notes does not exceed U.S.$ 5,000 or its equivalent.', '[]'::jsonb, 'Low', 1002),
  ('ai-nt-13337-3', '2, Annex 3', 'Keep the CDF to take unused foreign exchange out', 'Visitors who do not encash all declared foreign exchange should keep the CDF to show Customs on departure.', '3. Visitors to India may please note that in case they do not wish to encash all the foreign exchange declared below they should retain this form with them for production to the Customs at the time of their departure from India to enable them to take with them the unutilised balance.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13337'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13338
update document set summary = '["This amends the Financial Statements Directions for these banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(12)(vi) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(12)(vi) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13338' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13338' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13338-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(12)(vi) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13338-2', '3, 10(12)(vi)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'A bank shall disclose in the annual report that ‘deposit insurance premium as applicable was paid to DICGC within the prescribed timelines’.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13338-3', '3, 10(12)(vi)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13338'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13339
update document set summary = '["This amends the Financial Statements Directions for primary co-operative banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(11)(vi) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(11)(vi) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13339' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13339' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13339-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(11)(vi) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13339-2', '3, 10(11)(vi)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'deposit insurance premium as applicable was paid to DICGC within the prescribed timelines', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13339-3', '3, 10(11)(vi)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13339'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13340
update document set summary = '["This amends the Financial Statements Directions for rural co-operative banks after DICGC introduced its Risk Based Premium framework on February 6, 2026.", "The disclosure on deposit insurance premium in paragraph 10(11)(v) is replaced, with effect from April 1, 2026.", "The bank must state in its annual report that deposit insurance premium as applicable was paid to DICGC within the prescribed timelines.", "If the bank did not pay on time, it must disclose that too, along with any arrears for the current and previous year."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces paragraph 10(11)(v) on payment of DICGC insurance premium with a disclosure that premium was paid on time, and of any late payment or arrears, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13340' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13340' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13340-1', '4', 'Use the new DICGC premium disclosure from April 1, 2026', 'Apply the revised paragraph 10(11)(v) in annual reports from April 1, 2026.', '4. The above amendments shall come into force from April 1, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13340-2', '3, 10(11)(v)', 'Disclose timely payment of DICGC premium', 'State in the annual report that deposit insurance premium was paid to DICGC within the prescribed timelines.', 'deposit insurance premium as applicable was paid to DICGC within the prescribed timelines', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13340-3', '3, 10(11)(v)', 'Disclose any late premium payment', 'If premium was not paid on time, say so in the annual report, along with any arrears.', 'In case the bank has not paid as per the required timelines, the same shall also be disclosed.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13340'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13341
update document set summary = '["Banks holding currency chests must keep them open on March 31, 2026, a Tuesday and public holiday, like a normal working day.", "This follows RBI''s February 3, 2026 circular asking bank branches that handle Government receipts and payments to stay open that day, so Government transactions are counted in FY 2025-26.", "Currency chest holding banks must tell their linked branches about this."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Asks currency chest holding banks to keep their chests open on March 31, 2026 and to inform their linked branches.', ai_penalties = '[]'::jsonb
 where code = 'nt-13341' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13341' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13341-1', '1', 'Keep currency chests open on March 31, 2026', 'Run currency chest operations on March 31, 2026 as on a normal working day.', 'Since such transactions might necessitate operations at CCs, the banks are advised to keep their CCs open on March 31, 2026, akin to a normal working day.', '["Due: March 31, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13341-2', '2', 'Inform linked branches', 'Tell all branches linked to your currency chests that the chests will be open on March 31, 2026.', '2. The CC holding banks shall keep the linked branches suitably informed.', '["Due: March 31, 2026"]'::jsonb, 'Medium', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13341'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13342
update document set summary = '["The UN Security Council''s ISIL (Da''esh) and Al-Qaida sanctions committee added two individuals to its list on March 26, 2026 (press releases SC/16323 and SC/16324).", "The two are Sami Jasim Muhammad Jaata Al-Jaburi (QDi.437) and Abd El Hamid Salim Ibrahim Brukan Al-Khatouni (QDi.438), both from Iraq and linked to ISIL finances.", "They are now subject to the UN asset freeze, travel ban and arms embargo.", "All RBI regulated entities, including banks, co-operative banks, NBFCs, ARCs and AIFIs, must screen for these names and act under Chapter IX of the KYC Directions and the UAPA Order.", "Any delisting request received must be forwarded electronically to the Joint Secretary (CTCR) at the Ministry of Home Affairs."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Tells regulated entities that the UNSC has listed two individuals on the ISIL and Al-Qaida sanctions list, and to screen and act under the UAPA Order.', ai_penalties = '[]'::jsonb
 where code = 'nt-13342' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13342' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13342-1', '2', 'Screen for the two newly listed individuals', 'Add QDi.437 and QDi.438 and their aliases to sanctions screening and check existing accounts.', 'approved the addition of the entries specified below to its ISIL (Da’esh) and Al-Qaida Sanctions List of individuals and entities subject to assets freeze, travel ban and arms embargo set out in paragraph 1 of Security Council resolution 2734 (2024), and adopted under Chapter VII of the Charter of the United Nations.', '[]'::jsonb, 'High', 1001),
  ('ai-nt-13342-2', '1', 'Keep no accounts for UNSC listed names', 'Under the KYC Directions and section 51A of UAPA, hold no account in the name of anyone on the UNSC terrorist lists.', 'it does not have any account in the name of individuals / entities appearing in the lists of individuals and entities, suspected of having terrorist links, which are approved by and periodically circulated by the United Nations Security Council (UNSC).', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13342-3', '6', 'Act under Chapter IX and the UAPA Order', 'Take action under Chapter IX of the KYC Directions and follow the UAPA Order of February 02, 2021, as amended on April 22, 2024.', '6. In view of the above, regulated entities are advised to take appropriate action in terms of Chapter IX of the aforementioned Directions and strictly follow the procedure as laid down in the UAPA Order dated February 02, 2021 (amended on April 22, 2024) annexed to the Directions.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13342-4', '8', 'Forward delisting requests to MHA', 'Send any delisting request you receive electronically to the Joint Secretary (CTCR), Ministry of Home Affairs.', '8. Further, as per the instructions from the Ministry of Home Affairs (MHA), any request for de-listing received by any regulated entity is to be forwarded electronically to Joint Secretary (CTCR), MHA for consideration.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13342-5', '9', 'Comply carefully with the UNSC update', 'Note the UNSC communication and comply with it carefully.', '9. Regulated entities are advised to take note of the aforementioned UNSC communications and ensure meticulous compliance.', '[]'::jsonb, 'High', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13342'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13344
update document set summary = '["RBI has set a limit on the open Rupee position (NOP-INR) that Authorised Dealers can hold in the onshore deliverable market.", "The NOP-INR position must stay within US$ 100 million at the end of every business day.", "Authorised Dealers must come within the limit as soon as they can, and no later than April 10, 2026.", "RBI uses this power under the Risk Management and Inter-Bank Dealings Master Direction, which lets it set NOP-INR limits for exchange rate management."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Sets a new end-of-day cap of US$ 100 million on Authorised Dealers'' NOP-INR positions in the onshore deliverable market, to be met by April 10, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13344' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13344' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13344-1', '2', 'Keep NOP-INR within US$ 100 million each day', 'Hold the onshore deliverable NOP-INR position at or below US$ 100 million at the close of each business day.', '2. Accordingly, it has now been decided that Authorised Dealers shall ensure that their NOP-INR positions in the onshore deliverable market shall be maintained within US$ 100 million at the end of each business day.', '[]'::jsonb, 'High', 1001),
  ('ai-nt-13344-2', '2', 'Meet the new limit by April 10, 2026', 'Bring positions within the limit at the earliest, and no later than April 10, 2026.', 'Authorised Dealers shall ensure compliance with the above at the earliest but no later than April 10, 2026.', '["Due: 2026-04-10"]'::jsonb, 'High', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13344'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13345
update document set summary = '["RBI has changed how ECB returns are treated and how the Late Submission Fee (LSF) is worked out under the FEMA reporting Master Direction.", "Form ECB 1 and Revised Form ECB 1 are now treated as returns that do not capture flows, and their LSF is computed on that basis.", "LSF is charged per return, so each late Form ECB 2 under a Loan Registration Number counts as a separate instance for the fixed part of the fee.", "The designated AD Category I bank must send the complete, certified return to RBI within seven calendar days of receiving it from the borrower.", "LSF is paid to the RBI Regional Office by NEFT or RTGS after RBI emails an acknowledgment of the return, and the AD bank must track that its customers pay it.", "The changes apply from April 01, 2026."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Reclassifies Form ECB 1 returns for LSF, makes LSF per return for Form ECB 2, sets a seven-day submission window for AD banks and a new LSF payment route, from April 01, 2026.', ai_penalties = '[{"text": "A Late Submission Fee applies to delayed ECB returns. It is charged per return, and each late Form ECB 2 under an LRN is a separate instance for the fixed component.", "paras": ["2(ii)", "2(iv)"]}]'::jsonb
 where code = 'nt-13345' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13345' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13345-1', '3', 'Apply the new ECB return rules from April 01, 2026', 'Use the revised ECB return and LSF rules for returns handled on or after April 01, 2026.', '3. These directions shall come into effect from April 01, 2026.', '["Due: 2026-04-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13345-2', '2(i)', 'Compute LSF on Form ECB 1 as a non-flow return', 'Treat Form ECB 1 and Revised Form ECB 1 as returns that do not capture flows when working out the late fee.', 'Late Submission Fee for delayed submission of these forms shall be computed accordingly', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13345-3', '2(ii)', 'Count each late Form ECB 2 separately', 'Charge the fixed LSF component for each delayed Form ECB 2 filed under an LRN as a separate instance.', '(ii) LSF amount is per return. Therefore, each delayed submission of Form ECB 2 return submitted under a Loan Registration Number (LRN) shall be treated as a separate instance for computation of the fixed component of LSF', '[]'::jsonb, 'Medium', 1003),
  ('ai-nt-13345-4', '2(iii)', 'Send borrower returns to RBI within seven days', 'Submit each complete, certified ECB return to RBI within seven calendar days of receiving it from the borrower.', '(iii) The designated AD Category I bank shall submit the return (complete in all aspects) received from the eligible borrower, along with due certification, to the Reserve Bank within seven calendar days from the date of its receipt', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13345-5', '2(iv)', 'Route LSF payment by NEFT or RTGS', 'LSF is paid to the RBI Regional Office by NEFT or RTGS after RBI''s acknowledgment email, following the instructions in that email.', '(iv) The LSF, wherever applicable, shall be payable at the Regional Office concerned of the Reserve Bank by way of NEFT or RTGS, post receipt of an e-mail from the Reserve Bank acknowledging receipt of the return.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13345-6', '2(v)', 'Monitor customers'' LSF payments', 'For late returns, track that customers pay the applicable LSF.', '(v) In case of delayed submission of returns, the designated AD Category I bank shall monitor payment of applicable LSF by their customers/ constituents.', '[]'::jsonb, 'Medium', 1006),
  ('ai-nt-13345-7', '4', 'Tell customers about the changes', 'AD banks may inform their customers concerned about this circular.', '4. Authorised Dealer banks may bring the contents of the circular to the notice of their customers/ constituents concerned.', '[]'::jsonb, 'Low', 1007)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13345'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13346
update document set summary = '["RBI has reissued its February 2026 credit facility amendments in revised form, replacing them in full.", "A new acquisition finance chapter lets banks fund Indian non-financial companies buying control of a target, under a Board policy.", "Bank funding is capped at 75 per cent of deal value, the acquirer must bring its own funds, and its debt to equity must stay at or below 3:1.", "A new section sets LTV ceilings and limits for loans against eligible securities, such as Rs 1 crore per individual and Rs 25 lakh for IPO, FPO or ESOP loans.", "A new chapter covers credit to capital market intermediaries, which must be fully secured and cannot fund their own proprietary trading.", "New definitions are added, including acquisition finance, bridge finance, CMIs, eligible securities, LTV and margin.", "The changes apply from July 1, 2026, or earlier if a bank adopts them in full. Existing loans run to maturity."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Rewrites Chapter XI on acquisition finance, replaces Chapter XIII with a section on loans against eligible securities, adds Chapter XIII A on credit to capital market intermediaries, and adds new definitions, from July 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13346' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13346' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13346-1', '4', 'Apply revised credit rules from July 1, 2026', 'Follow the revised rules from July 1, 2026, or earlier if the bank adopts them in full. Existing loans and guarantees run to maturity, but fresh or renewed ones must comply.', 'Any outstanding loan / guarantee up to this date shall be permitted to continue until their respective maturity; however, fresh loans / guarantees or existing loans / guarantees renewed from the date of adoption / coming into force of these Directions shall comply with these Directions.', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13346-2', '170D', 'Adopt a Board policy on acquisition finance', 'Have a Board approved acquisition finance policy with underwriting benchmarks on exposure limits, equity contribution, leverage and cash-flow certainty.', '170D. Banks shall put in place a Board approved policy on acquisition finance, suitably incorporating the underwriting benchmarks that address the structural complexities of such transactions, in particular relating to exposure limits, equity contribution, leverage multiples, and cash-flow certainty.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13346-3', '170G', 'Check acquirer net worth and profit track record', 'A listed acquirer needs net worth of at least Rs 500 crore and net profit in each of the last three years. An unlisted one also needs an investment grade rating.', '(i) If listed on a recognized stock exchange in India: (a) Minimum net worth of ₹500 crore; and (b) Net profit after taxes reported in each of the previous three consecutive financial years.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13346-4', '170I', 'Cap bank funding at 75 per cent of deal value', 'Total bank finance for the acquisition cannot exceed 75 per cent of the acquisition value as independently assessed by the bank.', '170I. Total bank financing shall not exceed 75 per cent of the acquisition value', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13346-5', '170J', 'Require the acquirer''s own funds for the rest', 'The acquirer must pay the balance from its own funds, which excludes borrowings and similar instruments.', '170J. The acquiring company must contribute the remaining amount out of its own funds.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13346-6', '170K', 'Take a corporate guarantee for SPV or subsidiary deals', 'Where finance goes to a subsidiary or SPV, get a corporate guarantee from the acquiring company.', '170K. A corporate guarantee from the acquiring company shall be mandatory in cases of acquisition finance extended to a subsidiary or an SPV of the acquiring company.', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13346-7', '170L', 'Keep acquirer debt to equity at 3:1 or less', 'After the acquisition, the acquirer''s consolidated debt to equity ratio must stay at or below 3:1 at all times.', '170L. Post-acquisition, Debt to Equity ratio at the acquiring company’s consolidated balance sheet level shall not exceed 3:1 on a continuous basis.', '[]'::jsonb, 'High', 1007),
  ('ai-nt-13346-8', '170N', 'Complete control within 12 months', 'Control must be established within 12 months of the first disbursal, in one transaction or a linked series.', '170N. Control may be established through a single transaction, or a series of inter-connected transactions but completed within 12 months from the date of first disbursal of the acquisition finance.', '[]'::jsonb, 'Medium', 1008),
  ('ai-nt-13346-9', '170O', 'Do not fund related-party acquisitions', 'The acquirer and the target must not be related parties, except for stake increases allowed under 170N.', '170O. The acquiring company and the target company shall not be related parties', '[]'::jsonb, 'High', 1009),
  ('ai-nt-13346-10', '170P', 'Secure the loan on the target''s instruments', 'Secure acquisition finance with the target company instruments through which control is acquired.', 'Provided that, acquisition finance shall be secured by the financial instruments issued by the target company through which control over it is acquired by the acquiring company, without prejudice to the provisions of Section 19(2) of the BR Act 1949.', '[]'::jsonb, 'High', 1010),
  ('ai-nt-13346-11', '170S', 'Set aggregate limits for acquisition finance', 'Fix limits on total acquisition finance exposure within the regulatory concentration limits.', '170S. Banks shall fix limits for their aggregate exposures towards acquisition finance', '[]'::jsonb, 'Medium', 1011),
  ('ai-nt-13346-12', '219A', 'Write a policy for loans against securities', 'The policy must set collateral selection, portfolio and borrower limits, single security limits, LTV and haircuts, and valuation and margin call rules.', 'The policy shall, at the minimum, specify the criteria for selecting securities as collateral; determining portfolio-level as well as single borrower/group borrower limits; concentration limits for exposure to single securities; LTV/margins and haircuts for different securities; and rules for ongoing valuation and margin calls.', '[]'::jsonb, 'High', 1012),
  ('ai-nt-13346-13', '219C', 'Match collateral maturity to loan tenor', 'Securities taken as collateral must have residual maturity at least as long as the loan tenor.', '(3) ensure that the residual maturity of the securities initially taken as collateral, or subsequently substituted for the original collateral securities, is equal to or longer than the tenor of the loan.', '[]'::jsonb, 'Medium', 1013),
  ('ai-nt-13346-14', '219H', 'Fix LTV breaches within seven working days', 'Monitor LTV continuously and correct any breach immediately, within seven working days at the latest.', '219H. LTV shall be monitored on an ongoing basis and a bank shall take steps to rectify the breaches immediately, but in no case later than seven working days from the day of occurrence of such a breach.', '[]'::jsonb, 'High', 1014),
  ('ai-nt-13346-15', '219K', 'Cap share loans to individuals at Rs 1 crore', 'Loans to an individual against eligible securities other than G-secs, debt securities and debt MF units are capped at Rs 1 crore across the banking system.', '219K. The amount of loan from the banking system that can be granted to individuals against eligible securities, other than those mentioned in paragraph 219J above, shall be capped at ₹1 crore per individual.', '[]'::jsonb, 'High', 1015),
  ('ai-nt-13346-16', '219M', 'Cap IPO, FPO and ESOP loans at Rs 25 lakh', 'Loans to an individual for IPO, FPO or ESOP subscriptions are capped at Rs 25 lakh, with at least 25 per cent cash margin.', '219M. Banks may grant loans to individuals after ensuring due diligence for subscribing to shares under initial public offer (IPO), follow-on public offer (FPO), or under employee stock option plan (ESOP) upto ₹25 lakh per individual at the banking system level.', '[]'::jsonb, 'Medium', 1016),
  ('ai-nt-13346-17', '219T', 'Lend only to regulated CMIs', 'Give credit only to capital market intermediaries that are registered with and comply with a financial sector regulator.', '219T. Credit facilities may be extended only to CMIs which are registered and regulated by a financial sector regulator and are in compliance with the prudential norms prescribed by such regulator.', '[]'::jsonb, 'High', 1017),
  ('ai-nt-13346-18', '219V', 'Set counterparty and aggregate CMI limits', 'Put in place counterparty and aggregate exposure limits for CMIs within the overall capital market exposure limits.', '219V. Banks shall put in place counterparty as well as aggregate exposure limits for CMIs, within the overall prudential limits for CME', '[]'::jsonb, 'Medium', 1018),
  ('ai-nt-13346-19', '219Z', 'Do not fund CMI proprietary trading', 'No credit to a CMI to buy securities on its own account, apart from the stated exceptions such as market makers.', '219Z. Banks shall not provide credit facilities to a CMI for acquisition of securities on its own account, including for proprietary trading or investments.', '[]'::jsonb, 'High', 1019),
  ('ai-nt-13346-20', '219ZB', 'Fully secure all CMI credit facilities', 'Credit to CMIs, including intraday limits, must be fully secured, with a 40 per cent minimum haircut on equity shares.', '219ZB. Without prejudice to paragraphs 219Z and 219ZA, all credit facilities to CMIs, including intraday facilities, unless otherwise stated, shall be provided on a fully secured basis (i.e. 100 per cent collateral).', '[]'::jsonb, 'High', 1020),
  ('ai-nt-13346-21', '219ZD', 'Keep collateral cover with margin call clauses', 'Maintain collateral cover on an ongoing basis and include explicit margin call provisions in facility agreements.', '219ZD. The collateral cover, as applicable, shall be maintained on an ongoing basis and the facility agreements shall have explicit provisions for margin calls in the event of shortfalls.', '[]'::jsonb, 'Medium', 1021)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13346'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13347
update document set summary = '["RBI has reissued its February 2026 concentration risk amendments in revised form, to match the revised credit facility rules.", "Capital market exposure now counts direct and indirect exposures, including CMI credit, acquisition finance, bridge finance and IPCs.", "Total CME is capped at 40 per cent of eligible capital, direct investment at 20 per cent, and acquisition finance at 20 per cent within the 40 per cent.", "Banks need intra-day sub-limits for single counterparties and in total, under a Board approved policy.", "Some exposures are left out of CME, such as investments in own subsidiaries and the critical financial infrastructure listed in Annex II.", "New rules say how each exposure is valued for CME, including IPCs at 30 or 50 per cent of the net settlement obligation.", "The changes apply from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Inserts new paras 95A, 98A, 101A, 107A and 107B on what counts as capital market exposure, its 40, 20 and 20 per cent ceilings, exclusions and valuation, and substitutes the Annex II list.', ai_penalties = '[]'::jsonb
 where code = 'nt-13347' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13347' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13347-1', '4', 'Apply revised CME rules by July 1, 2026', 'The rules apply from the date a bank adopts the revised credit facility rules, or from July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13347-2', '95A', 'Count direct and indirect capital market exposure', 'Include direct and indirect exposures, fund and non-fund based, in capital market exposure, such as CMI credit, acquisition finance and IPCs.', '95A. CME of a bank shall include both its direct exposures and indirect exposures (both fund based and non-fund based)', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13347-3', '98A', 'Keep total CME within 40 per cent of capital', 'Aggregate capital market exposure, solo and consolidated, cannot exceed 40 per cent of the eligible capital base.', '(1) The aggregate CME of a bank, on both solo and consolidated basis, shall not exceed 40 per cent of its eligible capital base.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13347-4', '98A', 'Keep direct investment CME within 20 per cent', 'Direct capital market investment exposure cannot exceed 20 per cent of the eligible capital base, solo and consolidated.', '(2) A bank’s direct capital market exposure, consisting of investment exposures as per paragraph 95A, shall not exceed 20 per cent of eligible capital base on both solo and consolidated basis.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13347-5', '98A', 'Cap acquisition finance at 20 per cent of capital', 'Total acquisition finance exposure cannot exceed 20 per cent of the eligible capital base, inside the 40 per cent CME ceiling.', '(3) A bank’s aggregate exposure to acquisition finance shall not exceed 20 per cent of its eligible capital base, within the aggregate CME ceiling of 40 per cent, both on a solo and consolidated basis.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13347-6', '98A', 'Set intra-day CME sub-limits', 'Within the CME limit, set a sub-limit for intra-day exposure to a single counterparty and an aggregate intra-day limit.', '(4) Within its aggregate CME limit, a bank shall have a separate sub-limit for intra-day exposure to a single counterparty, as well as an aggregate limit for all intra-day exposures.', '[]'::jsonb, 'Medium', 1006),
  ('ai-nt-13347-7', '99', 'Stay within the ceilings at all times', 'The ceilings are maximums. A bank may set lower ones but must meet them on an ongoing basis.', 'A bank shall adhere to the ceilings on an ongoing basis.', '[]'::jsonb, 'High', 1007),
  ('ai-nt-13347-8', '6(1)(v)', 'Have a Board policy on intra-day CME limits', 'The Board must approve a policy for intra-day capital market exposure limits within the aggregate CME limits.', 'Policy for fixing intra-day exposure limits to the capital markets within the prudential limits prescribed in these Directions for a bank’s aggregate capital market exposures (CME).', '[]'::jsonb, 'Medium', 1008),
  ('ai-nt-13347-9', '107A', 'Measure credit exposure at the higher of limit or outstanding', 'Reckon fund and non-fund credit exposures for CME at the higher of the sanctioned limit or the outstanding.', '(2) Credit exposures, both fund-based and non-fund-based, shall be reckoned for CME with reference to sanctioned limits or outstanding, whichever is higher.', '[]'::jsonb, 'Medium', 1009),
  ('ai-nt-13347-10', '107A', 'Count IPC exposures at the set percentages', 'Count intraday IPCs under T+1 at 30 per cent, and overnight IPCs under T+2 at 50 per cent, of the net settlement obligation.', '(i) Intraday exposures under T+1 settlement cycle - 30 per cent of the net settlement obligation', '[]'::jsonb, 'Medium', 1010),
  ('ai-nt-13347-11', '100', 'Comply with Section 19(2) on converted shares', 'Shares from debt conversion in restructuring or insolvency are exempt from CME ceilings, but Section 19(2) of the BR Act still applies.', 'Nonetheless, banks shall comply with the provisions of Section 19(2) of the Banking Regulation Act, 1949.', '[]'::jsonb, 'Medium', 1011)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13347'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13348
update document set summary = '["RBI has reissued its February 2026 capital adequacy amendment on irrevocable payment commitments (IPCs) in revised form.", "An IPC that a bank gives a stock exchange clearing corporation for a client is a financial guarantee with a 100 per cent credit conversion factor.", "Capital is held only on the part counted as capital market exposure under the concentration risk rules, at a 125 per cent risk weight.", "The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment and substitutes para 84(6): capital on IPCs is now held on the amount counted as CME, at a 125 per cent risk weight.', ai_penalties = '[]'::jsonb
 where code = 'nt-13348' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13348' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13348-1', '4', 'Apply the revised IPC capital rule by July 1, 2026', 'The rule applies from adoption of the revised credit facility rules or July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13348-2', '84(6)', 'Treat IPCs as financial guarantees', 'Treat an IPC issued to a clearing corporation for a client as a financial guarantee with a 100 per cent CCF.', 'Issue of irrevocable payment commitment by a bank to clearing corporations of stock exchanges on behalf of its client is a financial guarantee with a CCF of 100 per cent.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13348-3', '84(6)', 'Hold capital on the CME amount at 125 per cent', 'Maintain capital on the IPC amount counted as CME, with a 125 per cent risk weight.', 'Thus, capital is to be maintained on the amount taken for CME and the risk weight shall be 125 per cent thereon.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13348'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13349
update document set summary = '["RBI has reissued its February 2026 disclosure amendment on capital market exposure in revised form.", "The old capital market exposure table in the Notes to Accounts is replaced with a new ''Exposure to Capital Markets'' table.", "The new table shows current and previous year amounts for direct investment, share-backed advances, CMI credit, acquisition finance, bridge finance, IPCs and clearing member exposures.", "The amounts must be computed under the concentration risk rules read with the credit facility rules.", "The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Deletes sub-para 10(5)(ii) and inserts a new 10(5)(iia) table on exposure to capital markets in the Notes to Accounts.', ai_penalties = '[]'::jsonb
 where code = 'nt-13349' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13349' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13349-1', '4', 'Apply the new disclosure by July 1, 2026', 'Use the new table from adoption of the revised credit facility rules or July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13349-2', '10(5)(iia)', 'Disclose the new capital market exposure table', 'Show each CME category, including CMI credit, acquisition finance and IPCs, for the current and previous year in the Notes to Accounts.', '(iia) Exposure to Capital Markets', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13349-3', '10(5)(ii)', 'Drop the old CME disclosure', 'Stop using the old sub-para 10(5)(ii) table.', '3(1)(i) Sub-paragraph 10(5)(ii) shall be deleted.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13349'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13350
update document set summary = '["RBI has reissued its February 2026 amendment to the rules on undertaking financial services in revised form.", "In para 18(4), item (ii)(a)iii now reads ''Acquisition finance and bridge finance for financing of promoter''s stake in new companies''.", "Item (ii)(b) now reads ''Lending to individuals against eligible securities''.", "The wording matches the revised credit facility rules issued the same day.", "The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment and substitutes items (ii)(a)iii and (ii)(b) of para 18(4) to name acquisition and bridge finance, and lending to individuals against eligible securities.', ai_penalties = '[]'::jsonb
 where code = 'nt-13350' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13350' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13350-1', '4', 'Apply the revised wording by July 1, 2026', 'The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13350-2', '18(4)', 'Update para 18(4)(ii)(a)iii to acquisition and bridge finance', 'Read the item as covering acquisition finance and bridge finance for a promoter''s stake in new companies.', 'Acquisition finance and bridge finance for financing of promoter''s stake in new companies', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13350-3', '18(4)', 'Update para 18(4)(ii)(b) to loans against eligible securities', 'Read the item as lending to individuals against eligible securities.', 'Lending to individuals against eligible securities', '[]'::jsonb, 'Medium', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13350'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13351
update document set summary = '["RBI has reissued its February 2026 credit facility amendments for these banks in revised form, replacing them in full.", "A new section on loans against eligible securities sets LTV ceilings, such as 60 per cent for listed shares, and a seven working day limit to fix breaches.", "Loans to an individual against shares and similar securities are capped at Rs 1 crore, and IPO, FPO or ESOP loans at Rs 25 lakh.", "A new chapter covers credit to capital market intermediaries, which must be regulated, fully secured and not used for proprietary trading.", "New definitions are added, including CMIs, eligible securities, LTV, margin and primary security.", "The changes apply from July 1, 2026, or earlier if a bank adopts them in full. Existing loans run to maturity."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Replaces Chapter XI with a section on loans against eligible securities, adds Chapter XIA on credit to capital market intermediaries, and adds new definitions, from July 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13351' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13351' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13351-1', '4', 'Apply revised credit rules from July 1, 2026', 'Follow the revised rules from July 1, 2026, or earlier if the bank adopts them in full. Existing loans and guarantees run to maturity, but fresh or renewed ones must comply.', 'Any outstanding loan/guarantee up to this date shall be permitted to continue until their respective maturity; however, fresh loans / guarantees or existing loans / guarantees renewed from the date of adoption/coming into force of these Directions shall comply with these Directions.', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13351-2', '201A', 'Write a policy for loans against securities', 'The policy must set collateral selection, portfolio and borrower limits, single security limits, LTV and haircuts, and valuation and margin call rules.', 'The policy shall, at the minimum, specify the criteria for selecting securities as collateral; determining portfolio-level as well as single borrower/group borrower limits; concentration limits for exposure to single securities; LTV/margins and haircuts for different securities; and rules for ongoing valuation and margin calls.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13351-3', '201C', 'Match collateral maturity to loan tenor', 'Securities taken as collateral must have residual maturity at least as long as the loan tenor.', '(3) ensure that the residual maturity of the securities initially taken as collateral, or subsequently substituted for the original collateral securities, is equal to or longer than the tenor of the loan.', '[]'::jsonb, 'Medium', 1003),
  ('ai-nt-13351-4', '201H', 'Fix LTV breaches within seven working days', 'Monitor LTV continuously and correct any breach immediately, within seven working days at the latest.', '201H. LTV shall be monitored on an ongoing basis and a bank shall take steps to rectify the breaches immediately, but in no case later than seven working days from the day of occurrence of such a breach.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13351-5', '201K', 'Cap share loans to individuals at Rs 1 crore', 'Loans to an individual against eligible securities other than G-secs, debt securities and debt MF units are capped at Rs 1 crore across the banking system.', '201K. The amount of loan from the banking system that can be granted to individuals against eligible securities other than those mentioned in paragraph 219J above shall be capped at ₹1 crore per individual.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13351-6', '201M', 'Cap IPO, FPO and ESOP loans at Rs 25 lakh', 'Loans to an individual for IPO, FPO or ESOP subscriptions are capped at Rs 25 lakh, with at least 25 per cent cash margin.', '201M. Banks may grant loans to individuals after ensuring due diligence for subscribing to shares under initial public offer (IPO), follow-on public offer (FPO), or under employee stock option plan (ESOP) upto ₹25 lakh per individual at the banking system level.', '[]'::jsonb, 'Medium', 1006),
  ('ai-nt-13351-7', '201S', 'Lend only to regulated CMIs', 'Give credit only to capital market intermediaries that are registered with and comply with a financial sector regulator.', '201S. Credit facilities may be extended only to CMIs which are registered and regulated by a financial sector regulator and are in compliance with the prudential norms prescribed by such regulator.', '[]'::jsonb, 'High', 1007),
  ('ai-nt-13351-8', '201U', 'Set counterparty and aggregate CMI limits', 'Put in place counterparty and aggregate exposure limits for CMIs within the overall capital market exposure limits.', '201U. Banks shall put in place counterparty as well as aggregate exposure limits for CMIs, within the overall prudential limits for CME', '[]'::jsonb, 'Medium', 1008),
  ('ai-nt-13351-9', '201Y', 'Do not fund CMI proprietary trading', 'No credit to a CMI to buy securities on its own account, apart from the stated exceptions such as market makers.', '201Y. Banks shall not provide credit facilities to a CMI for acquisition of securities on its own account, including for proprietary trading or investments.', '[]'::jsonb, 'High', 1009),
  ('ai-nt-13351-10', '201ZA', 'Fully secure all CMI credit facilities', 'Credit to CMIs, including intraday limits, must be fully secured, with a 40 per cent minimum haircut on equity shares.', '201ZA. Without prejudice to para 201Yand 201Z all credit facilities to CMIs. including intraday facilities, unless otherwise stated, shall be provided on a fully secured basis (i.e. 100 per cent collateral).', '[]'::jsonb, 'High', 1010),
  ('ai-nt-13351-11', '201ZC', 'Keep collateral cover with margin call clauses', 'Maintain collateral cover on an ongoing basis and include explicit margin call provisions in facility agreements.', '201ZC. The collateral cover, as applicable, shall be maintained on an ongoing basis and the facility agreements shall have explicit provisions for margin calls in the event of shortfalls.', '[]'::jsonb, 'Medium', 1011)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13351'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13352
update document set summary = '["RBI has reissued its February 2026 concentration risk amendments for these banks in revised form, to match the revised credit facility rules.", "Capital market exposure now counts direct and indirect exposures, including CMI credit, IPCs and loans to buy promoter shares in infrastructure companies.", "Total CME is capped at 40 per cent of Tier 1 capital and direct investment at 20 per cent, on solo and consolidated basis.", "Banks need intra-day sub-limits for single counterparties and in total, under a Board approved policy.", "Some exposures are left out of CME, such as joint ventures and the critical financial infrastructure listed in Annex I.", "New rules say how each exposure is valued for CME, including IPCs at 30 or 50 per cent of the net settlement obligation.", "The changes apply from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Inserts new paras 28A, 31A, 34A, 40A and 40B on what counts as capital market exposure, its 40 and 20 per cent ceilings, exclusions and valuation, deletes paras 28, 30, 31, 34 and 35 to 42, and substitutes Annex I.', ai_penalties = '[]'::jsonb
 where code = 'nt-13352' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13352' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13352-1', '4', 'Apply revised CME rules by July 1, 2026', 'The rules apply from the date a bank adopts the revised credit facility rules, or from July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13352-2', '28A', 'Count direct and indirect capital market exposure', 'Include direct and indirect exposures, fund and non-fund based, in capital market exposure, such as CMI credit, IPCs and loans for promoter shares in infrastructure companies.', '28A. CME of a bank shall include both its direct exposures and indirect exposures (both fund-based and non-fund-based)', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13352-3', '31A', 'Keep total CME within 40 per cent of Tier 1', 'Aggregate capital market exposure, solo and consolidated, cannot exceed 40 per cent of Tier 1 capital.', '(1) The aggregate CME of a bank, on both solo and consolidated basis, shall not exceed 40 per cent of its Tier 1 capital.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13352-4', '31A', 'Keep direct investment CME within 20 per cent', 'Direct capital market investment exposure cannot exceed 20 per cent of Tier 1 capital, solo and consolidated.', '(2) A bank''s direct capital market exposure, consisting of investment exposures as per paragraph 28A(1) shall not exceed 20 per cent of Tier I Capital on both solo and consolidated basis', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13352-5', '31A', 'Set intra-day CME sub-limits', 'Within the CME limit, set a sub-limit for intra-day exposure to a single counterparty and an aggregate intra-day limit.', '(3) Within its aggregate CME limit, a bank shall have a separate sub-limit for intra-day exposures to a single counterparty, as well as an aggregate limit for all intra-day exposures.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13352-6', '32', 'Stay within the ceilings at all times', 'The ceilings are maximums. A bank may set lower ones but must meet them on an ongoing basis.', 'A bank shall adhere to the ceilings on an ongoing basis.', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13352-7', '6(1)(iv)', 'Have a Board policy on intra-day CME limits', 'The Board must approve a policy for intra-day capital market exposure limits within the aggregate CME limits.', 'Policy for fixing intra-day exposure limits to the capital markets within the prudential limits prescribed in these Directions for a bank''s aggregate capital market exposures (CME).', '[]'::jsonb, 'Medium', 1007),
  ('ai-nt-13352-8', '40A', 'Measure credit exposure at the higher of limit or outstanding', 'Reckon fund and non-fund credit exposures for CME at the higher of the sanctioned limit or the outstanding.', '(2) Credit exposures, both fund based, and non-fund based, shall be reckoned for CME with reference to sanctioned limits or outstanding, whichever is higher.', '[]'::jsonb, 'Medium', 1008),
  ('ai-nt-13352-9', '40A', 'Count IPC exposures at the set percentages', 'Count intraday IPCs under T+1 at 30 per cent, and overnight IPCs under T+2 at 50 per cent, of the net settlement obligation.', '(i) Intraday exposures under T+1 settlement cycle - 30 per cent of the net settlement obligation', '[]'::jsonb, 'Medium', 1009),
  ('ai-nt-13352-10', '33', 'Comply with Section 19(2) on converted shares', 'Shares from debt conversion in restructuring or insolvency are exempt from CME ceilings, but Section 19(2) of the BR Act still applies.', 'Nonetheless, banks shall comply with the provisions of Section 19(2) of the Banking Regulation Act, 1949.', '[]'::jsonb, 'Medium', 1010)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13352'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13353
update document set summary = '["RBI has reissued its February 2026 capital adequacy amendment for these banks on irrevocable payment commitments (IPCs) in revised form.", "An IPC that a bank gives a stock exchange clearing corporation for a client is a financial guarantee with a 100 per cent credit conversion factor.", "Capital is held only on the part counted as capital market exposure under the concentration risk rules, at a 125 per cent risk weight.", "The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment and substitutes para 74(6): capital on IPCs is now held on the amount counted as CME, at a 125 per cent risk weight.', ai_penalties = '[]'::jsonb
 where code = 'nt-13353' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13353' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13353-1', '4', 'Apply the revised IPC capital rule by July 1, 2026', 'The rule applies from adoption of the revised credit facility rules or July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13353-2', '74(6)', 'Treat IPCs as financial guarantees', 'Treat an IPC issued to a clearing corporation for a client as a financial guarantee with a 100 per cent CCF.', 'Issue of irrevocable payment commitment by a bank to clearing corporations of stock exchanges on behalf of its client is a financial guarantee with a CCF of 100 per cent.', '[]'::jsonb, 'Medium', 1002),
  ('ai-nt-13353-3', '74(6)', 'Hold capital on the CME amount at 125 per cent', 'Maintain capital on the IPC amount counted as CME, with a 125 per cent risk weight.', 'Thus, capital is to be maintained on the amount taken for CME and the risk weight shall be 125 per cent thereon.', '[]'::jsonb, 'High', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13353'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13354
update document set summary = '["RBI has reissued its February 2026 disclosure amendment for these banks on capital market exposure in revised form.", "The old capital market exposure table in the Notes to Accounts is replaced with a new ''Exposure to Capital Markets'' table.", "The new table shows current and previous year amounts for direct investment, share-backed advances, CMI credit, loans to buy promoter shares in infrastructure companies, underwriting, IPCs and clearing member exposures.", "The amounts must be computed under the concentration risk rules read with the credit facility rules.", "The change applies from adoption of the revised credit facility rules or July 1, 2026, whichever is earlier."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces the February 13, 2026 amendment. Deletes sub-para 10(5)(ii) and inserts a new 10(5)(iia) table on exposure to capital markets in the Notes to Accounts.', ai_penalties = '[]'::jsonb
 where code = 'nt-13354' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13354' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13354-1', '4', 'Apply the new disclosure by July 1, 2026', 'Use the new table from adoption of the revised credit facility rules or July 1, 2026, whichever comes first.', 'or from July 1, 2026, whichever is earlier', '["Due: 2026-07-01"]'::jsonb, 'High', 1001),
  ('ai-nt-13354-2', '10(5)(iia)', 'Disclose the new capital market exposure table', 'Show each CME category, including CMI credit, promoter share loans for infrastructure and IPCs, for the current and previous year in the Notes to Accounts.', '3(1) (ii) After sub-paragraph 10(5)(ii), the following new sub- paragraph (iia) shall be inserted', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13354-3', '10(5)(ii)', 'Drop the old CME disclosure', 'Stop using the old sub-para 10(5)(ii) table.', '3(1)(i) Sub-paragraph 10(5)(ii) shall be deleted.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13354'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13356
update document set summary = '["Goa has formed a new district, Kushavati, notified on December 31, 2025.", "RBI has made State Bank of India the lead bank for Kushavati, with district working code 02W.", "Lead banks for the other districts in Goa stay the same."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Assigns lead bank responsibility for the new Kushavati district in Goa to State Bank of India. No change for other Goa districts.', ai_penalties = '[]'::jsonb
 where code = 'nt-13356' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13356' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13356-1', '1', 'Note the new Kushavati district in Goa', 'Goa has notified a new district, Kushavati. Lead banks should update their district records and lead bank arrangements.', 'The Government of Goa has notified formation of new district, viz., Kushavati in the state of Goa vide Gazette Notification No. 16/29/1/2023-Rev-I/3259 dated December 31, 2025.', '[]'::jsonb, 'Low', 1001),
  ('ai-nt-13356-2', '2', 'Keep existing Goa lead bank roles', 'Lead bank roles in the other districts of Goa do not change.', '2. There is no change in the Lead Banks of the other districts in the state of Goa.', '[]'::jsonb, 'Low', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13356'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;
