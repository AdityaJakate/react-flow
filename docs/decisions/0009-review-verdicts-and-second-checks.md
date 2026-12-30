# 0009: Record every review verdict, lock editors' edits, and check the checkers

Date: 28 December 2026. Status: accepted.

## Problem

Until now an editor could only mark a duty "reviewed" or take the mark back. There was no way to record *why* a line was
wrong, to fix it so that the next AI reading didn't undo the fix, to split two duties the AI ran together, or to take a
wrong duty out without the AI adding it back. One person's tick was final, even on the duties that hurt most when wrong
(a date in the calendar, a return to RBI, a prohibition), and nobody checked whether editors' ticks were right. Readers who
reported an error never heard back, and the contact they left stayed forever next to their message.

## Options considered

1. **Keep the review flag, add a free-text note.** Cheap, but nothing could be counted, nothing stopped the AI from
   overwriting an editor's fix, and one person stays the only check.
2. **Full four-eyes on everything.** Every line checked twice. Safe, but with one or two editors it stops the work.
3. **Typed verdicts in an append-only record, locks on edited fields, a memory of what editors took out, second checks
   where a mistake costs most, and a blind audit that decides where second checks are still needed.**

## Decision and why

Option 3.

- **Verdicts** (`obligation_review`, V56): accept, edit, reject, split, merge, add, take back, second check pass and fail.
  Each row keeps who, when, a reason code (condition left out, wrong date or number, wrong paragraph, not the entity's
  duty, withdrawn rule, two duties in one, wording unclear, other), a note, fingerprints of RBI's text and of the AI line
  the editor was shown, and the changes field by field. The table refuses updates and direct deletes (V66; a row goes
  only with its duty); taking a verdict back adds a row. A
  verdict sent with the line's fingerprint is refused when the line changed meanwhile. The older
  `POST /obligations/{code}/review` is now accept / take back.
- **Locks**: every field an editor changes is listed on the duty (`locked_fields`); `AiObligationSync` never overwrites a
  locked field, matches an edited duty by the AI's own title and citation (`ai_title`, `ai_para`), and never retires a
  duty an editor edited or checked because a reading didn't find it. A reject waiting for its second check is left as
  it is by a reading (neither changed nor retired), and a checked duty's bearer is not moved out of the register by the
  rules. This had to ship before chapter-by-chapter re-reading (C1). Verdicts, second checks, audits and batch accepts
  lock the duty's row while they run, so two editors can't both decide the same second check.
- **Memory of what editors took out** (`obligation_rejection`): a rejected, split or merged-away AI duty is remembered by
  its cited paragraphs and title words; a new reading's duty with the same fingerprint (or 80% of the same words, same
  paragraphs) is not added. Taking a reject back withdraws it.
- **Second checks** (V57): an edit that changes a meaning word, a number, a date or the citation always waits for a
  different editor, and so does rejecting a high-risk duty (it stays in the register until the second check passes) or
  merging one into another duty (if that second check fails, the merged duties come back).
  High-risk duties (a date, a return, a prohibition, a board approval, a penalised theme) also wait while their duty type
  is in full mode. A waiting line is labelled "Edited, second check pending" (or "Checked once, ...") and is left out of
  the calendar.
- **Blind audit**: 10% of lines checked by one editor are sampled (25% high risk, one in five of each batch), shown to
  another editor without saying who checked them. A fail sends the line, or its whole batch, back to the queue. A duty
  type moves from full second checks to sampling after 100 audited lines at 2% errors or fewer, and goes back when its last
  30 days run above 2%.
- **Batch accept** of up to 10 clean lines (passed every automatic check, not high risk) per document, off while batch
  audits of the last 30 days run above 3% errors.
- **Risk-ordered queue**: reader reports, then high risk, then failed checks (including the AI checker's doubts), then the
  rest; or one document at a time with progress.
- **AI checker** (V58): a second model call asks whether the exact sentence supports the duty. It never sets a label: it
  can only push a line up the queue and lower "passed automatic checks" to "AI draft". It is kept only if it catches at
  least 30% of the hand-checked set's mismatches that the rules miss (the Accuracy page shows the rate once it has run).
- **Readers' reports** (V59, V60): typed, with statuses the reader follows by a private link. Contacts are kept in their
  own table, shown masked, revealed only with an admin-log entry, and deleted 90 days after the report is closed (DPDP Act
  2023). Old "done" reports became "checked, no change" with a note saying the outcome wasn't recorded; their close
  day is unknown, so their contacts are kept 90 days from the migration (V66) rather than deleted on the first run.
- **Terms** (V61): the weekly email sign-up keeps the terms version the reader saw; the text is `docs/terms-of-use.md`.

## What it costs

With one editor account, every high-risk accept and every meaning-changing edit stays pending, and the audit queue stays
empty; the screens say so. Many duties have a date, so the high-risk group is large until audits move types to sampling.
More tables and more rows per verdict. The meaning-change test is word and figure based: a new "must" or a changed number
is caught, a reworded condition without a meaning word is not.

## When to revisit

When there are two or more editors and a few hundred audits (check the per-type error rates on Review stats), when the
AI checker's catch rate is measured with a key (drop it if under 30%), or when the 90-day contact window needs legal
review.
