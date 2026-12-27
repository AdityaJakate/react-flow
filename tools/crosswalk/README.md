# Crosswalk data: old circular -> where its rules went

Two sources, both RBI's own:

1. **The repeal list inside a Master Direction** (source `md_annex`). Read by the app itself
   (`crosswalk/RepealAnnexParser`, run by `CrosswalkBackfill`) from the paragraphs the RBI import stores. Nothing for
   this source is generated here.
   - Checked on 26 Dec 2026: the Directions of 28 Nov 2025 and later that were opened (NBFC ALM Directions 2025,
     id=12949; NBFC Supervisory Returns Directions 2026, id=13587) have **no** such annex: their repeal paragraph names
     the circular that communicated the repeal (DOR.RRC.REC.302/33-01-010/2025-26 of 28 Nov 2025) instead. Older
     Master Directions do have one, e.g. the KYC Direction 2016 (id=11566): "List of Circulars or part thereof
     repealed with the issuance of Master Direction" (Sr.No. | Circular No. | Date). The test fixture
     `backend/src/test/resources/rbi/md-11566-repeal-appendix.html` is copied from that page.

2. **RBI's list of withdrawn circulars** (source `withdrawn_list`):
   https://www.rbi.org.in/Scripts/NotificationUserWithdrawnCircular.aspx. `build_v45.py` turns
   `captures/withdrawn-dor-part1.txt` into `V45__withdrawn_circulars_part1.sql`.
   - The page has three sections. The Department of Regulation section (shown after clicking its heading) is
     1,682,807 characters of page snapshot; only its first 140 rows (S No. 1-140, Feb 13, 2026 back to Jan 17, 2024)
     were read. The rest of that section, the Department of Supervision section and the RRA 2.0 section (which has
     no circular numbers) were **not** loaded. Reading the whole list needs a fetch that can save the page to disk.

`python3 -I build_v45.py > ../../backend/src/main/resources/db/migration/V45__withdrawn_circulars_part1.sql`
