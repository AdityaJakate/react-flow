# 0007: Quote the exact sentence, and check AI lines with rules before labelling them

Date: 28 December 2026. Status: accepted.

## Problem

An AI duty's quote was the whole first cited paragraph, so the quote check almost always passed and told a reader little. Paragraphs were found by number alone across the whole document, so a duty in Chapter IV citing "2" could get Chapter I's paragraph 2 as its quote and still pass. "5.1" was read as paragraph 5. Nothing checked the AI's figures, its "shall" versus "may", or its summary, yet every AI line carried the same "AI, not checked" label and AI drafts went into exports and the calendar.

## Options considered

1. **Ask the AI to check itself.** A second model call per duty. It costs credits and is the same kind of reader we are trying to check.
2. **Keep whole-paragraph quotes and add a person.** Accurate, but 22,000 duties wait months for an editor.
3. **Exact sentence plus rule checks.** Keep paragraph numbers whole and tell chapters apart ("IV/2"); quote the one sentence that sets the duty, stored with its offsets and a SHA-256 of the paragraph; check every figure, every meaning word and the due wording with small rule classes, no AI. Label a line by what passed.

## Decision and why

Option 3. `ParagraphIndex` resolves "IV/2", "Ch IV, 2" or a bare "2" (one chapter only; several is AMBIGUOUS and the duty is dropped and counted, never guessed). `SentencePicker` picks the sentence, `QuoteVerifier.verifySpan` checks it is exactly where it says in an unchanged paragraph, `FactCheck` checks figures, `MeaningWords` checks direction words, `DueRuleParser.readsDueText` checks the due wording. A line that passes all four, and whose quote isn't waiting to be placed, is labelled "Passed automatic checks · not read by a person" (`AUTO_CHECKED`); an editor's check stays "Checked by an editor". Everything else is "AI draft · not checked". Results are stored on the obligation (migration V52) and worked out again each morning, after the AI duty pass and by the re-anchor job.

Older quotes are moved by a manual job, `re-anchor-quotes`, not a migration: it needs the parsers, can run again after RBI's text is imported, and keeps codes, titles and review marks. Until it runs, quotes in documents that repeat numbers across chapters are hidden and counted by the trust gate.

Exports follow the labels: AI drafts are always left out of the CSV and the calendar (an `includeUncheckedAi=true` request is ignored) and of the weekly email; the calendar also waits for an editor on returns, prohibitions, board approvals and penalised themes. Each file says how many lines it left out and why.

## What it costs

Rules read words, not meaning: a sentence can pass every check and still be read wrongly, which is why the label says "not read by a person". Where RBI's paragraph text isn't stored the exact-sentence check can't run, so nothing there can pass; on the current data almost every line stays an AI draft and the exports are nearly empty until RBI's text is imported and the re-anchor job is run. Summaries stored before this change have no citations and stay AI drafts until the document is simplified again.

## When to revisit

When the hand-checked set (phase 1, B9) shows a check passing lines a person would reject, or failing many a person would keep. Phase 2 adds documents that hit the 25-duty limit to the gate: see 0010, where the limit is per chapter and the gate counts chapters at their limit from the run record.
