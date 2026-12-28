# 0008: Measure against a hand-checked set, and keep a record of every AI reading

Date: 28 December 2026. Status: accepted.

## Problem

0007 labels each AI line by the rule checks it passes, but nothing said how good the register is as a whole: how many of RBI's duties it finds (recall), how many of its duties are real (precision), whether it cites the right paragraph. A prompt change could make things worse and nobody would know. Nor was there a record of which model and prompt read which text, what it cost, or why duties were dropped, and a new prompt could only be tried by overwriting the live register.

## Options considered

1. **Trust the rule checks alone.** They check each line against its own quote; they can't see a duty that is missing or a quote on the wrong sentence of the right paragraph.
2. **Have people label a sample.** The right answer, and still the goal, but no reviewer was available for this phase.
3. **A hand-checked ("golden") set labelled by an AI compliance agent, scored by rules, spot-checked by a person later.** Plus a record of every AI reading, a monthly token budget and shadow runs.

## Decision and why

Option 3, said plainly: **the hand-checked set was labelled by AI compliance agents working from RBI's own pages, not by people.** It can be wrong. Several files say `"complete": false` (part of RBI's text could not be fetched verbatim; see their `gaps`), and some sentences are fragments with " ... " for words left out. A person should spot-check it, starting with the incomplete files, before any score is used to judge a release. The Accuracy page says who labelled it.

- The set: `backend/src/main/resources/golden/<code>.json`, one per document (12 now), format as in the labelling guide: each duty's chapter, paragraph, clause, exact sentence, plain "must do", due wording, conditions and meaning words; and sentences that look like duties but are not. `GoldenSet` refuses a file that breaks the format, by name.
- The scorer (`GoldenScorer`, pure): pairs a register duty with a gold duty when its quote holds the gold sentence, else when its quoted sentence shares 80% of its words with it or is an 8-word-or-longer part of it, else when it cites the same paragraph and its title and plain line share half their words with the gold duty. Closest first, one-to-one. Text is compared ignoring case, spacing, quote marks, dashes, footnote marks and Rs./₹; fragments match piece by piece in order. Six percentages: recall, precision, citation accuracy, exact span, meaning kept, due agreement; null when nothing to count. Overall, overall for complete files only, and per document with gold and register duty counts, fragments and completeness, so a reader can judge how far to trust each number. Hand-checked documents not in the register are listed and not scored.
- Admin > Accuracy shows the latest score (`golden_run`, migration V55) with the trust gate; Score now runs the manual job `golden-score`.
- `GoldenScoreIntegrationTest` scores the register that a fresh install's migrations leave and fails when any overall measure drops more than 3 points below `golden/baseline.json` (written on purpose with `-Dgolden.recordBaseline=true`; the test fails when the file is missing).
- `ai_run` (migration V54): one row per AI reading: provider, model, `PROMPT_VERSION` (now "8"), a SHA-256 of the exact input, tokens, duties returned, kept, and dropped by reason. A document whose input and prompt version equal its last good reading is not sent again ("Unchanged"). `app.ai.monthly-token-budget` (0 = no limit) stops a run before the next document once the month's readings reach it.
- Shadow runs (`shadow=true` on the simplify job, or a document's shadow-run endpoint) write duties to `obligation_candidate`. The document page shows them against the live duties (added, changed field by field, removed); Promote stores the reading as a live run would, keeping codes, but only if RBI's text is unchanged since; Discard drops it. Both are audit-logged.

## What it costs

A score is only as good as the labels. Pairing goes by words: a duty that quotes a whole paragraph (most of today's register) pairs with any gold duty in it, which flatters recall per pair and lowers exact span. Precision reads low on incomplete files, since duties from unlabelled text find no partner. The first baseline (migrated register, no RBI text imported): recall 18.2%, precision 90.2%, citation accuracy 99.5%, exact span 66.5%, meaning kept 83.1%, due agreement 6.3%. Low recall is mostly the 25-duty cap and coarse duties against a set that splits every action.

## When to revisit

When a person has spot-checked the set (then say so here and in the files' `labelledBy`), when RBI's text is imported and the register re-anchored (record a new baseline), or when the scorer's pairing rules are shown to pair duties a person would not.
