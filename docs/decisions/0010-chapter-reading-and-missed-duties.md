# 0010: Read long documents chapter by chapter, and find the duty sentences no duty covers

Date: 28 December 2026. Status: accepted. Builds on 0007 and 0008.

## Problem

One AI call read a whole document and kept at most 25 duties. A Master Direction with ten chapters and two hundred
duties came back with 25, and nothing said which sentences were left. The gold set (0008) showed it: recall was 18%
while precision was 90%, mostly because of the limit. The trust gate only reported documents at exactly 25 duties.
Three other gaps: a duty that is RBI's own ("the Reserve Bank shall publish") or a borrower's sat in the entity's
register; a duty had one date at most, so a rule in force from next April showed as due now; and older texts name
classes that no longer exist (NBFC-ND-SI, NBFC-D), so who they cover was read as "all NBFCs".

## Options considered

1. **A bigger limit in one call.** Long answers get worse towards the end and cost the same however much is kept; the
   AI still decides alone what was missed.
2. **One call per chapter, with the Preliminary chapter repeated first.** Each call sees the definitions and who is
   covered, the limit applies per chapter, and the same leading text each time lets the provider cache it.
3. **Count the duty words in RBI's text and compare.** Rules, no AI: every sentence with "shall", "should", "must",
   "is required to" or "are advised to" either has a duty, a reason it sets none, or is a possible missed duty.

## Decision and why

Options 2 and 3 together. `ChapterReading` cuts a document with more than one chapter, or longer than
`app.ai.chunk-chars` (60,000), into parts; the first chapter and any chapter named preliminary, introduction or
definitions go first in every call. Duties of all parts are put together and stored by `AiObligationSync` once, so
codes are kept as for any reading. If any part fails, or the budget stops the run partway, nothing is stored: a
partial reading would retire the duties of the parts it never read. `ai_run` gets one row per call (job
`ai-simplify-chapter`, its part's label, `cap_hit`) under the document's row, which carries the totals and alone counts
toward the budget. Prompt version 9.

`DutySentenceScanner` reads every sentence of RBI's stored text (or the duties' stored quotes when the text isn't
stored). A sentence is covered when a live duty's exact quote overlaps it, or a duty on the same paragraph holds half
its words. `BearerRules` reads the sentence's subject: RBI, the customer, the auditor or another body are not the
entity's, so such sentences never count as missed and such duties leave the register (kept, flagged, shown to editors).
An open sentence makes its document "extraction incomplete" until an editor adds a duty, picks the duty that covers it,
or gives a reason. A document is scanned after each AI reading, after each editor's verdict that changes its duties
(once the verdict commits), by the job, and when the completeness page is opened. The trust gate now requires both no
document at its limit in a call (from `ai_run`) and no incomplete document that applies today; the weekly email leaves
incomplete documents out as well. A duty an editor checked stays in the register even when the rules read another
bearer: only an editor moves it out. "Shall include" counts as a definition only after a defined term; "The policy shall
include ..." is a duty sentence.

`InForceDates` gives each duty three dates by rules only: issued, in force from (its own "with effect from" words,
its paragraph's start, its due rule's start, the document's commencement sentence, its effective date, its issue date)
and first due. The calendar uses the first due date for duties that start later. `entity_class_alias` maps older class
names to today's entity type and, where the class fixes them, the layers and NBFC type; where the layer depends on size
it maps the type only and says so.

Circulars' annexes after "Yours faithfully" are now read as chapters ("Annex I"), so their duties can be found and cited.

## What it costs

More calls per long document, and the Preliminary text is paid for each time (less where the provider caches it). The
scan is a rough test: a duty that paraphrases a sentence may not cover it, so editors will see some false "possible
missed duties"; the safer error. On today's data, where most documents have only stored quotes, the scan sees only the
quoted paragraphs, and the gate stays shut until editors work through the open sentences. The bearer is read from the
subject alone, so "the bank shall ensure that the borrower signs" stays the bank's, as it should, but a subject the
rules don't know is read as the entity's. Removing a duty from the register by bearer writes no change-log entry for
readers.

## When to revisit

When the gold set's recall with an AI key shows chapter reading isn't closing the gap; when editors mark more than
about a third of open sentences "explains only" or "repeats another" (the coverage test is too strict); or when RBI's
text is imported for most documents and the stored-quote fallback can go.
