-- Plain-language summaries, obligations and penalties for 12 more RBI notifications issued since November 28, 2025,
-- written in advance from each document's text on rbi.org.in and tied to its paragraph numbers.
-- They are marked as AI text. Documents an editor wrote up (summary_kind null with a summary) are left alone.
-- Built by tools/ai-summaries/build_ai_migration.py; edit the JSON files there, not this file.
-- nt-13288
update document set summary = '["Agency banks must keep every branch that handles government business open on Tuesday, March 31, 2026, though it is a public holiday.", "The Government of India asked for this so that all government receipts and payments for 2025-26 are accounted for in that financial year.", "Banks must tell the public that these banking services are available that day."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Asks agency banks to open their government business branches on the March 31, 2026 public holiday and to publicise it.', ai_penalties = '[]'::jsonb
 where code = 'nt-13288' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13288' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13288-1', '1', 'Open government business branches on March 31', 'Keep every branch that deals with government business open for transactions on March 31, 2026.', 'Accordingly, Agency Banks are advised to keep all their branches dealing with government business open on March 31, 2026 (Tuesday).', '["Due: March 31, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13288-2', '2', 'Publicise the March 31 opening', 'Tell the public that these banking services are available on March 31, 2026.', '2. Banks shall give due publicity about the availability of above banking services on this day.', '["Due: March 31, 2026"]'::jsonb, 'Medium', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13288'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13289
update document set summary = '["From April 1, 2026, the investment limits under the Voluntary Retention Route (VRR) for FPI investment in debt are folded into the General Route limits.", "VRR investments in central government securities (including Treasury Bills), state government securities and corporate debt securities count against the General Route limit for each.", "All VRR investments held on April 1, 2026 move to the matching General Route limits.", "FPIs that chose a retention period longer than the minimum may exit the VRR, fully or partly, once the minimum retention period ends.", "The annex amends the Master Direction on non-resident investment in debt instruments, setting the VRR limit at ₹2,50,000 crore or higher as RBI notifies."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Folds Voluntary Retention Route limits into the General Route limits from April 1, 2026 and lets FPIs exit after the minimum retention period.', ai_penalties = '[]'::jsonb
 where code = 'nt-13289' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13289' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13289-1', '3', 'Apply the VRR changes from April 1, 2026', 'Apply the revised Voluntary Retention Route rules from April 1, 2026.', '3. These Directions shall come into force with effect from April 01, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13289-2', '2', 'Count VRR investments under General Route limits', 'Reckon VRR investments in government and corporate debt securities against the General Route limit for each kind of security.', 'The investment limits under the VRR shall be subsumed under the investment limit for FPI investments under the General Route.', '["Due: April 1, 2026"]'::jsonb, 'High', 1002),
  ('ai-nt-13289-3', '3', 'Move existing VRR holdings to the General Route', 'Transfer all VRR investments held on April 1, 2026 to the matching General Route limits.', 'All existing investments under VRR on April 01, 2026, shall be transferred to the respective investment limits under the General Route.', '["Due: April 1, 2026"]'::jsonb, 'High', 1003),
  ('ai-nt-13289-4', '2', 'Allow exit after the minimum retention period', 'Let FPIs with a longer retention period liquidate fully or partly and exit the VRR once the minimum retention period ends.', 'FPIs that have availed retention periods longer than the minimum retention period stipulated in the Directions shall have the option of liquidating their portfolio, fully or partly, and exiting the VRR after the end of the minimum retention period.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13289-5', '4', 'Tell constituents about the change', 'Bring this circular to the notice of constituents and customers concerned.', '4. AD Category – I banks may bring the contents of this circular to the notice of their constituents and customers concerned.', '[]'::jsonb, 'Low', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13289'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13290
update document set summary = '["This amends the Master Direction on lending to the MSME sector for MSE loans sanctioned or renewed on or after April 1, 2026.", "Banks must not take collateral security for loans up to ₹20 lakh to MSE units, and should give collateral-free loans up to ₹20 lakh to all units financed under PMEGP.", "Banks may raise the collateral-free limit to ₹25 lakh under their internal policy, based on the unit''s track record and financial position.", "Banks may use Credit Guarantee Scheme cover where it applies.", "Taking gold and silver pledged voluntarily by the borrower for loans within the collateral-free limit does not breach the rule.", "Paragraph 6.5 of the Master Direction is deleted."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Raises the collateral-free MSE loan limit to ₹20 lakh, allows up to ₹25 lakh by internal policy and permits voluntary gold and silver pledges, from April 1, 2026.', ai_penalties = '[]'::jsonb
 where code = 'nt-13290' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13290' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13290-1', '4', 'Apply to MSE loans from April 1, 2026', 'Apply the new collateral rules to all MSE loans sanctioned or renewed on or after April 1, 2026.', '4. The above amendment shall come into force for all loans to MSE borrowers sanctioned or renewed on or after April 01, 2026.', '["Due: April 1, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13290-2', '3(i)', 'Take no collateral on MSE loans up to ₹20 lakh', 'Do not accept collateral security for loans up to ₹20 lakh to units in the MSE sector.', 'Banks are mandated not to accept collateral security in the case of loans up to ₹20 lakh extended to units in the MSE sector.', '["Due: April 1, 2026"]'::jsonb, 'High', 1002),
  ('ai-nt-13290-3', '3(i)', 'Give collateral-free PMEGP loans up to ₹20 lakh', 'Extend collateral-free loans up to ₹20 lakh to all units financed under PMEGP, run by KVIC.', 'Banks are also advised to extend collateral-free loans up to ₹20 lakh to all units financed under the Prime Minister Employment Generation Programme (PMEGP) administered by KVIC.', '["Due: April 1, 2026"]'::jsonb, 'High', 1003),
  ('ai-nt-13290-4', '3(i)', 'Set a policy for loans up to ₹25 lakh', 'Decide in your internal policy whether to waive collateral for loans up to ₹25 lakh, based on track record and financial position.', 'Banks may, on the basis of good track record and financial position of the MSE units, increase the limit to dispense with the collateral requirement for loans up to ₹25 lakh as per their internal policy.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13290-5', '3(i)', 'Treat voluntary gold and silver pledges correctly', 'Accept gold and silver only when the borrower pledges them voluntarily for loans within the collateral-free limit.', 'However, accepting gold and silver as collateral pledged voluntarily by borrowers for loans sanctioned by the banks upto the collateral free limit, will not be construed as a violation of the above mandate', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13290-6', '3(ii)', 'Drop paragraph 6.5', 'Stop applying paragraph 6.5 of the Master Direction, which is deleted.', 'ii. Paragraph 6.5 shall stand deleted.', '[]'::jsonb, 'Low', 1006)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13290'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13291
update document set summary = '["RBI withdraws its January 27, 2021 circular on strengthening grievance redress in banks with immediate effect from February 11, 2026.", "Complaint disclosures now sit in the Financial Statements: Presentation and Disclosures Directions of November 28, 2025.", "Compensation limits are higher under the Reserve Bank Integrated Ombudsman Scheme, 2026, and the Internal Ombudsman Directions, 2026 let Internal Ombudsmen recommend compensation.", "Banks must still keep an effective grievance redress mechanism and keep strengthening it under current instructions and their Board-approved policies."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Withdraws the 2021 grievance redress circular for scheduled banks, since its contents are now covered elsewhere, while keeping the duty to run an effective grievance redress system.', ai_penalties = '[]'::jsonb
 where code = 'nt-13291' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13291' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13291-1', '4', 'Stop relying on the 2021 circular', 'Treat the January 27, 2021 grievance redress circular as repealed from February 11, 2026.', 'stands withdrawn with immediate effect and shall be treated as repealed from the date of this circular.', '["Due: February 11, 2026"]'::jsonb, 'Medium', 1001),
  ('ai-nt-13291-2', '3', 'Keep an effective grievance redress mechanism', 'Keep running and strengthening your customer grievance redress system under current instructions and your Board-approved policies.', '3. It is clarified that this withdrawal is without prejudice to the obligations of banks to maintain an effective customer grievance redress mechanism and to continuously strengthen their internal grievance redress systems, in terms of extant regulatory and supervisory instructions and the bank’s own Board-approved policies.', '[]'::jsonb, 'High', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13291'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13292
update document set summary = '["This amends the Income Recognition, Asset Classification and Provisioning Directions, 2025 with immediate effect from February 13, 2026.", "On Standard advances, banks now recognise overdue interest, fee, commission and other income on accrual basis, without any matching provision.", "The change brings income recognition into line with other regulated entities.", "For credit facilities that are not Standard, including those guaranteed by Government, income is recognised only on actual receipt.", "If any credit facility becomes NPA, all unrealised income accrued and credited in past periods must be reversed.", "Paragraphs 52 to 56 and 58 are deleted, and new paragraphs 52A and 58A are added."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Lets banks book income on Standard advances on accrual basis without a matching provision, and keeps cash basis and reversal rules for other accounts.', ai_penalties = '[]'::jsonb
 where code = 'nt-13292' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13292' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13292-1', '5', 'Apply the changes now', 'Apply the amended income recognition rules from February 13, 2026.', '5. The above amendments shall come into force with immediate effect.', '["Due: February 13, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13292-2', '4(ii)', 'Book income on Standard advances on accrual basis', 'Recognise interest, fee, commission and other income on Standard credit facilities on accrual basis, without a matching provision.', 'A bank may recognise income, including interest, fee, commission or other income, on accrual basis in respect of credit facilities which are classified as ‘Standard’, without the requirement of making any matching provision.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13292-3', '4(ii)', 'Use cash basis for non-Standard facilities', 'Recognise income on credit facilities that are not Standard, including Government-guaranteed ones, only when it is actually received.', 'For credit facilities which are not classified as ‘Standard’, including those guaranteed by Government, income shall be recognized on actual receipt basis i.e. cash basis.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13292-4', '4(v)', 'Reverse unrealised income when an account turns NPA', 'When a credit facility becomes NPA, reverse all past income accrued and credited that has not been realised.', '58A. If any credit facility, including bills purchased and discounted, as well as those guaranteed by Government, becomes NPA, the entire interest, fees, commission and other income accrued and credited to income account in the past periods, shall be reversed if the same is not realised.', '[]'::jsonb, 'High', 1004),
  ('ai-nt-13292-5', '4(ii)', 'Base the policy on recovery record', 'Base your income recognition policy on the record of recovery.', '52A.The policy on income recognition should be based on record of recovery.', '[]'::jsonb, 'Medium', 1005)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13292'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13293
update document set summary = '["This amends the NBFC Credit Facilities Directions, 2025 with immediate effect from February 13, 2026.", "It follows the NBFC Income Recognition, Asset Classification and Provisioning Amendment Directions, 2026 issued the same day.", "Paragraph 25 (1) now says that asset classification of individual loans, and the provisioning that follows, are governed by the NBFC Income Recognition, Asset Classification and Provisioning Directions, 2025."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Points the NBFC credit facilities rules to the income recognition and asset classification directions for loan classification and provisioning.', ai_penalties = '[]'::jsonb
 where code = 'nt-13293' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13293' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13293-1', '4', 'Apply the change now', 'Apply the amended paragraph 25 (1) from February 13, 2026.', '4. The above amendment shall come into force immediately.', '["Due: February 13, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13293-2', '3', 'Classify and provide for loans under the IRACP directions', 'Classify individual loans and set provisions in line with the NBFC Income Recognition, Asset Classification and Provisioning Directions, 2025.', '25. (1) Asset classification of individual loan assets and consequent provisioning requirement', '[]'::jsonb, 'High', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13293'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13294
update document set summary = '["This amends the NBFC Income Recognition, Asset Classification and Provisioning Directions, 2025 with immediate effect from February 13, 2026.", "Default Loss Guarantee (DLG) arrangements are allowed only for digital lending and co-lending; this sets how they affect provisioning.", "An NBFC may count the DLG when setting Expected Credit Loss provisions at every stage, if Indian Accounting Standards allow it, which needs the DLG to be part of the loan''s contract terms and not recognised separately.", "NBFCs must make the disclosures that Ind AS 1 requires.", "Each time the DLG is invoked, the cover falls, so the NBFC must recompute ECL provisions across stages for the reduced cover.", "New paragraphs 36A, 36B and 36C are added, with a matching change in the NBFC Credit Facilities Directions."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Lets NBFCs factor Default Loss Guarantee cover into Expected Credit Loss provisions, with Ind AS 1 disclosures and recomputation after each invocation.', ai_penalties = '[]'::jsonb
 where code = 'nt-13294' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13294' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13294-1', '6', 'Apply the change now', 'Apply the new DLG provisioning rules from February 13, 2026.', '6. The above amendment shall come into force immediately.', '["Due: February 13, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13294-2', '4', 'Count DLG cover in ECL provisions only where Ind AS allows', 'Consider DLG cover when setting ECL provisions at all stages only if the DLG is integral to the loan contract and not recognised separately.', 'an NBFC may consider the DLG for determining provisions under the Expected Credit Loss framework across all stages, subject to the requirements as laid down under Indian Accounting Standards, which inter alia require the DLG arrangement to be integral to the contractual terms of the loan and the DLG not being recognised separately.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13294-3', '4', 'Make Ind AS 1 disclosures', 'Disclose DLG-covered portfolios as Ind AS 1 requires.', '36B. An NBFC shall comply with the disclosure requirements as prescribed under IndAS 1.', '[]'::jsonb, 'Medium', 1003),
  ('ai-nt-13294-4', '4', 'Recompute ECL after each DLG invocation', 'Each time the DLG is invoked, recompute ECL provisions across stages using the reduced DLG cover.', '36C. Since upon every event of invocation of DLG, the DLG cover reduces to the extent of invocation, an NBFC shall recompute their ECL provisioning requirements across stages, after duly adjusting for the reduced DLG cover.', '[]'::jsonb, 'High', 1004)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13294'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13304
update document set summary = '["The Government of Haryana created a new district, Hansi, by a Gazette Notification dated December 19, 2025.", "RBI has made Punjab National Bank the Lead Bank for Hansi, with district working code 02V.", "The Lead Banks of all other districts in Haryana stay the same."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Assigns Lead Bank responsibility for the new Hansi district in Haryana to Punjab National Bank.', ai_penalties = '[]'::jsonb
 where code = 'nt-13304' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13304' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13304-1', '1', 'Note the new Hansi district', 'Take note that Haryana has formed a new district, Hansi, and that its Lead Bank has been designated.', 'The Government of Haryana has notified formation of new district, viz., Hansi in the state of Haryana vide Gazette Notification No. 682-ARIC-03-2025/7392 dated December 19, 2025.', '[]'::jsonb, 'Low', 1001),
  ('ai-nt-13304-2', '2', 'Keep other Haryana Lead Banks unchanged', 'Lead Bank arrangements in the other districts of Haryana continue as before.', '2. There is no change in the Lead Banks of the other districts in the state of Haryana.', '[]'::jsonb, 'Low', 1002)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13304'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13305
update document set summary = '["The Foreign Exchange Management (Borrowing and Lending) (First Amendment) Regulations, 2026, dated February 09, 2026, were published in the official gazette on February 16, 2026.", "They change the External Commercial Borrowing (ECB) framework, following a draft RBI released for feedback on October 03, 2025.", "AD Category I banks must follow the amended Regulations when handling borrowing and lending transactions they cover.", "The ECB rules in the Master Direction on External Commercial Borrowings, Trade Credits and Structured Obligations, and the rupee borrowing rules for residents in the Master Direction on rupee borrowing and lending with NRIs and PIOs, now sit in the Regulations.", "So paras 1 to 12 of the ECB Master Direction, para 2 of the rupee borrowing Master Direction and Part I of the ECB FAQs are deleted.", "AD banks may tell their customers about the change."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Tells AD Category I banks to follow the amended FEMA Borrowing and Lending Regulations and deletes the ECB and rupee borrowing provisions now moved into them.', ai_penalties = '[]'::jsonb
 where code = 'nt-13305' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13305' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13305-1', '1', 'Follow the amended Borrowing and Lending Regulations', 'Handle borrowing and lending transactions under the 2026 amended Regulations.', 'Authorised Dealer Category I banks are directed to be guided by the amended Regulations while facilitating borrowing and lending transactions governed by these Regulations.', '["Due: February 16, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13305-2', '2, 3', 'Stop using the deleted Master Direction and FAQ provisions', 'Paras 1 to 12 of the ECB Master Direction, para 2 of the rupee borrowing Master Direction and Part I of the ECB FAQs are deleted; refer to the Regulations instead.', 'have been reviewed and consolidated in the Regulations.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13305-3', '4', 'Tell customers about the change', 'Bring the circular to the notice of customers and constituents concerned.', '4. Authorised Dealer banks may bring the contents of the circular to the notice of their customers/ constituents concerned.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13305'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13306
update document set summary = '["These regulations, dated February 09, 2026, amend the FEMA Borrowing and Lending Regulations, 2018 and came into force on publication in the Official Gazette.", "ECBs that already have a Loan Registration Number (LRN) continue under the old rules, but must be reported under the new ones.", "A new regulation 3A bars using borrowed funds for chit funds, Nidhi companies, real estate business, most farming, trading in development rights, most securities dealing, repaying restricted or NPA rupee loans, and on-lending for these.", "Individuals may borrow in rupees from an NRI or an OCI relative, if the money comes by inward remittance or from the lender''s NRE, NRO, FCNR(B) or SNRR account, and repayment goes only to the lender''s NRO account.", "A new ECB framework replaces Schedule I: any resident entity set up under a Central or State Act can borrow, up to USD 1 billion or 300 per cent of net worth, whichever is higher.", "ECBs need a minimum average maturity of three years, though manufacturers may borrow for one to three years up to USD 150 million, at costs in line with market conditions.", "Borrowers must get an LRN before drawdown and file Form ECB 1, Revised Form ECB 1 and Form ECB 2 through their designated AD bank, the last two within seven days of the month end.", "Designated AD banks must certify and pass on returns, share details where an investigation is pending, and report untraceable borrowers to RBI and the Directorate of Enforcement."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Rewrites the ECB framework in the FEMA Borrowing and Lending Regulations, adds end-use restrictions on borrowed funds and new rules for rupee loans from NRIs and OCI relatives.', ai_penalties = '[{"text": "A borrower that misses a reporting deadline may pay a late submission fee under RBI''s guidelines after completing the reporting.", "paras": ["Sch I 16(2)"]}]'::jsonb
 where code = 'nt-13306' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13306' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13306-1', '1(3)', 'Keep existing ECBs on old terms but report under new rules', 'ECBs with an LRN obtained before the amendment stay under the earlier rules, except that reporting follows the amended Regulations.', '(3) External Commercial Borrowings for which a Loan Registration Number (LRN) has been obtained before these regulations coming into effect shall continue in compliance with the then applicable regulations, except reporting which shall be undertaken as per the amended regulations.', '["Due: February 16, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13306-2', '3A(1)(h)', 'Do not use borrowed funds to repay restricted or NPA rupee loans', 'Borrowed funds cannot repay a domestic rupee loan taken for a restricted end-use or classified as an NPA.', '(h) Repayment of a domestic INR loan (i) which was availed for an end-use restricted under this regulation; or (ii) which is classified as a non-performing asset (NPA) as per the applicable prudential norms.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13306-3', '3A(1)(i)', 'Do not on-lend borrowed funds for restricted purposes', 'Borrowed funds cannot be lent on for any purpose they themselves cannot be used for.', '(i) On-lending for any of the purposes for which funds cannot be borrowed and utilised in this regulation.', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13306-4', '6(B)(vi)(a)', 'Receive rupee loans from NRIs through permitted channels', 'An individual''s rupee loan from an NRI or OCI relative must come by inward remittance or from the lender''s NRE, NRO, FCNR(B) or SNRR account.', '(a) The amount of loan should be received either by inward remittance from outside India or by debit to NRE / NRO / FCNR(B) / SNRR account of the lender', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13306-5', '6(B)(vi)(b)', 'Repay rupee loans from NRIs only to their NRO account', 'Such loans are non-repatriable, so interest and principal go only to the lender''s NRO account.', '(b) Borrowing shall be on non-repatriation basis; i.e. payment of interest and repayment of principal shall be made only to the NRO account of the lender.', '[]'::jsonb, 'Medium', 1005),
  ('ai-nt-13306-6', 'Sch I 5(1), Sch I 5(3)', 'Stay within the ECB borrowing limit', 'Keep ECB within USD 1 billion outstanding or total borrowing within 300 per cent of net worth, whichever is higher; borrowers regulated by financial sector regulators are exempt.', '(1) An eligible borrower may raise ECB up to the higher of (a) outstanding ECB up to USD 1 billion; or (b) total outstanding borrowing (external and domestic) up to 300 per cent of net worth as per the last audited standalone balance sheet of the borrower.', '[]'::jsonb, 'High', 1006),
  ('ai-nt-13306-7', 'Sch I 6(1)', 'Meet the three-year minimum average maturity', 'Raise ECB with a minimum average maturity period of three years, unless an exception applies.', '(1) An eligible borrower shall raise ECB with minimum average maturity period (MAMP) of three years.', '[]'::jsonb, 'High', 1007),
  ('ai-nt-13306-8', 'Sch I 6(2)', 'Cap short-tenor ECB for manufacturers at USD 150 million', 'Manufacturers may borrow for one to three years, with such ECB outstanding up to USD 150 million.', '(2) An eligible borrower engaged in manufacturing sector may also raise ECB with average maturity period between one year and three years, subject to the condition that outstanding amount of such ECBs shall not exceed USD 150 million.', '[]'::jsonb, 'Medium', 1008),
  ('ai-nt-13306-9', 'Sch I 7(1)', 'Price ECB in line with the market', 'Keep the cost of borrowing in line with prevailing market conditions.', '(1) The cost of borrowing shall be in line with prevailing market conditions.', '[]'::jsonb, 'Medium', 1009),
  ('ai-nt-13306-10', 'Sch I 9', 'Borrow from related parties at arm''s length', 'ECB from a related party must be on an arm''s length basis.', '9. Arm''s length principle – ECB from a related party shall be carried out on an arm''s length basis.', '[]'::jsonb, 'Medium', 1010),
  ('ai-nt-13306-11', 'Sch I 10(1)', 'Get an LRN before drawdown', 'Draw down ECB only after getting the Loan Registration Number from RBI through the designated AD Category I bank.', '(1) An eligible borrower shall drawdown ECB only after obtaining the Loan Registration Number (LRN) from Reserve Bank through the designated AD Category I bank.', '[]'::jsonb, 'High', 1011),
  ('ai-nt-13306-12', 'Sch I 11(3)', 'Do not issue guarantees for ECB as an RBI regulated entity', 'Entities regulated by RBI must not issue any type of guarantee for ECBs.', '(3) Entities regulated by the Reserve Bank shall not provide (issue) any type of guarantee.', '[]'::jsonb, 'High', 1012),
  ('ai-nt-13306-13', 'Sch I 1(3)', 'Disclose pending investigations in Form ECB 1', 'A borrower facing an investigation, adjudication or appeal under FEMA must disclose it in Form ECB 1 or Revised Form ECB 1.', 'The borrower shall, however, disclose information about the pending investigation, adjudication or appeal under ''Form ECB 1'' (or ''Revised Form ECB 1'' in case there is existing ECB).', '[]'::jsonb, 'Medium', 1013),
  ('ai-nt-13306-14', 'Sch I 16(1)(b)', 'File Revised Form ECB 1 within seven days', 'Report changes to reported ECB parameters within seven calendar days from the end of the month the change took effect.', '(b) ''Revised Form ECB 1'' for reporting any change in previously reported ECB parameters in ''Form ECB 1'', within seven calendar days from the end of the month in which such change was given effect', '[]'::jsonb, 'High', 1014),
  ('ai-nt-13306-15', 'Sch I 16(1)(c)', 'File Form ECB 2 within seven days', 'Report receipt of ECB proceeds and debt servicing within seven calendar days from the end of the month.', '(c) ''Form ECB 2'' for reporting receipt of ECB proceeds and debt servicing, within seven calendar days from the end of the month in which the proceeds were received or debt servicing was undertaken.', '[]'::jsonb, 'High', 1015),
  ('ai-nt-13306-16', 'Sch I 16(3)', 'Pass on borrower returns to RBI with certification', 'The designated AD Category I bank must submit borrowers'' applications and returns, with due certification, to RBI.', '(3) The designated AD Category I bank shall submit the application/return received from the eligible borrower, along with due certification, to the Reserve Bank in the manner and format advised for this purpose.', '[]'::jsonb, 'High', 1016),
  ('ai-nt-13306-17', 'Sch I 16(6), Sch I 16(7)', 'Report untraceable borrowers', 'If a borrower becomes untraceable after drawdown, the designated AD bank must inform RBI and the Directorate of Enforcement.', '(7) In case a borrower qualifies as untraceable after occurrence of a drawdown, the designated AD Category I banks shall inform the same to both, the Reserve Bank and the Directorate of Enforcement.', '[]'::jsonb, 'High', 1017)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13306'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13308
update document set summary = '["The ECB return forms in the Master Direction on Reporting under FEMA have been changed to match the revised ECB framework.", "Part V Annex I is replaced by the new Form ECB 1 and Revised Form ECB 1, and Part V Annex II by the new Form ECB 2.", "Authorised Persons may tell their customers about the change.", "The change takes effect immediately, from February 18, 2026."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Replaces Form ECB 1, Revised Form ECB 1 and Form ECB 2 in the FEMA reporting Master Direction with new formats for the revised ECB framework.', ai_penalties = '[]'::jsonb
 where code = 'nt-13308' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13308' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13308-1', '2, 5', 'Use the new ECB return formats now', 'Use the new Form ECB 1, Revised Form ECB 1 and Form ECB 2 from February 18, 2026.', '5. These directions shall come into force with immediate effect.', '["Due: February 18, 2026"]'::jsonb, 'High', 1001),
  ('ai-nt-13308-2', '1', 'Note why the forms changed', 'The ECB forms were changed to fit the revised ECB framework.', 'The forms for returns pertaining to ECB, prescribed under the Master Direction ibid, have been modified in light of the revised ECB Framework.', '[]'::jsonb, 'Low', 1002),
  ('ai-nt-13308-3', '3', 'Tell customers about the new forms', 'Bring the circular to the notice of customers and constituents concerned.', '3. Authorised Persons may bring the contents of the circular to the notice of their customers/ constituents concerned.', '[]'::jsonb, 'Low', 1003)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13308'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;

-- nt-13309
update document set summary = '["NUCFDC is the umbrella organisation set up to support primary co-operative banks with funding and services.", "Company law normally limits private placement offers to 200 persons a year, which would slow NUCFDC in taking all 1400-plus primary co-operative banks as members.", "A new paragraph 13A lets NUCFDC offer equity shares by private placement to more than 200 persons a year, but only to primary co-operative banks and NCDC.", "NUCFDC needs a Board approved resource planning policy, cannot lend against its own shares and must use the money for its RBI approved mandate.", "NUCFDC must send RBI''s Department of Regulation a quarterly statement on equity raised and subscribers within 15 days of each quarter end.", "The change applies immediately, from February 26, 2026, and lasts until March 31, 2029 unless RBI changes it."]'::jsonb, summary_kind = 'ai', ai_status = 'Done', ai_at = now(),
       ai_model = 'Claude, written in advance from RBI''s text', ai_error = null, ai_changes = 'Adds paragraphs 13A and 13B to the NBFC Miscellaneous Directions, letting NUCFDC place equity shares privately with more than 200 subscribers a year until March 31, 2029.', ai_penalties = '[]'::jsonb
 where code = 'nt-13309' and not (summary_kind is null and jsonb_array_length(summary) > 0);
delete from obligation o using document d where o.document_id = d.id and d.code = 'nt-13309' and o.source = 'ai'
   and not (d.summary_kind is null and jsonb_array_length(d.summary) > 0);
insert into obligation(code, document_id, para, title, plain, quote, steps, priority, applicability, sort_order, source)
select v.code, d.id, v.para, v.title, v.plain, v.quote, v.steps, v.priority, d.applicability, v.sort_order, 'ai'
  from (values
  ('ai-nt-13309-1', '4', 'Apply the private placement relaxation now', 'The relaxation for NUCFDC applies from February 26, 2026.', 'These Directions shall come into force with immediate effect.', '["Due: February 26, 2026"]'::jsonb, 'Medium', 1001),
  ('ai-nt-13309-2', '13A(1)', 'Have a Board approved resource planning policy', 'NUCFDC''s policy must cover the planning horizon and how often it will place shares.', 'covers the planning horizon and the periodicity of the private placement.', '[]'::jsonb, 'High', 1002),
  ('ai-nt-13309-3', '13A(2)', 'Offer shares only to primary co-operative banks and NCDC', 'Private placement offers under the relaxation can go only to primary co-operative banks and NCDC.', '(2) Offer/invitation for the private placement of equity shares under these guidelines shall only be made to UCBs and National Co-operative Development Corporation (NCDC).', '[]'::jsonb, 'High', 1003),
  ('ai-nt-13309-4', '13A(3)', 'State subscriber compliance duties in the offer document', 'The offer document must say that subscribing banks must follow all statutory and RBI requirements.', '(3) The offer document shall clearly state that UCBs must ensure compliance with all the applicable statutory requirements, as well as the extant instructions/directions issued by Reserve Bank when making an application for subscribing to the equity shares under the offer.', '[]'::jsonb, 'Medium', 1004),
  ('ai-nt-13309-5', '13A(4)', 'Do not lend against own shares', 'NUCFDC must not give loans or other credit against the security of its own shares.', '(4) NUCFDC shall not extend any loan or advance or any other kind of financial accommodation against the security of its own shares.', '[]'::jsonb, 'High', 1005),
  ('ai-nt-13309-6', '13A(5)', 'Use the money only for the approved mandate', 'Use capital raised this way only for purposes consistent with NUCFDC''s RBI approved mandate.', '(5) Proceeds of the share capital raised under these guidelines shall be used for the purposes consistent with the mandate of NUCFDC as approved by Reserve Bank.', '[]'::jsonb, 'Medium', 1006),
  ('ai-nt-13309-7', '13A(6)', 'Follow all other private placement rules', 'Apart from these Directions, comply with all statutory and regulatory rules on private placement.', '(6) Subject to the provisions of these Directions, NUCFDC shall ensure compliance with all the applicable statutory and regulatory requirements with regard to the private placement of securities.', '[]'::jsonb, 'Medium', 1007),
  ('ai-nt-13309-8', '13A(7)', 'Send RBI a quarterly statement within 15 days', 'Report equity raised, subscribers by number and category, and amounts for the quarter and cumulatively within 15 days of each quarter end.', 'the amount of equity raised, the number and category of subscribers and the subscription amounts (during the quarter as well as cumulatively) to the Department of Regulation, Reserve Bank of India, Central Office within 15 days from the close of a quarter.', '["Due: Within 15 days of each quarter end"]'::jsonb, 'High', 1008),
  ('ai-nt-13309-9', '13B', 'Note the relaxation ends on March 31, 2029', 'Paragraph 13A applies until March 31, 2029 unless RBI changes it.', '13B. The Directions contained in paragraph 13A shall remain in force from the date of issue till March 31, 2029, unless modified or withdrawn earlier or extended further by the Reserve Bank.', '["Due: March 31, 2029"]'::jsonb, 'Low', 1009)
  ) as v(code, para, title, plain, quote, steps, priority, sort_order)
  join document d on d.code = 'nt-13309'
 where d.summary_kind = 'ai'
on conflict (code) do nothing;
