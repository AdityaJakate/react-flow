# 0011: Keep every text of RBI's paragraphs as versions, and apply amendments to them as new versions that fail loudly

Date: 29 December 2026. Status: accepted. Builds on 0007 (exact sentences), 0009 (review record) and 0010.

## Problem

`paragraph.body` held one text per paragraph. A new reading of RBI's page replaced it (or, for most documents, was not
done at all, because the importer kept any text already there), and an amendment ("in paragraph 5.2, for the words
'fifteen days', the words 'seven days' shall be substituted") changed nothing in its parent: readers saw the parent's
old words, and a duty checked against them stayed "checked" though RBI had changed the sentence. The as-on picker
worked out statuses for a day but always showed today's text. When a document was withdrawn or superseded, or an
amendment deleted a paragraph, its duties simply stopped applying: nobody could tell where they went.

## Options considered

1. **Overwrite the paragraph and log the old text in `paragraph.history`.** Cheap, but the as-on view would have to
   replay history backwards, and a mistaken overwrite (a page that dropped text, an amendment read wrong) loses RBI's
   words.
2. **Versions with validity dates** (`paragraph_version`: valid from, valid to, who made it), with `paragraph.body`
   kept as the text valid today so every existing reader stays fast and unchanged.
3. **Rebuild amended text with the AI.** Fluent, but not checkable word for word; a wrong rebuild would quietly put
   words in RBI's mouth.

For amendments: (a) the AI applies them, (b) a rule grammar of RBI's set wordings, applying only what it can match,
or (c) editors apply them by hand.

## Decision and why

Option 2 with grammar (b), and editors for what the grammar can't do.

- **Versions.** A change closes the version covering the day (valid_to) and opens a new one; a version is never edited
  but for its end and the paragraph it belongs to (`VersionTimeline`, pure). V67 gives each existing paragraph one
  version, valid from its document's issue date, made by `import` (RBI's page) or `editor`, in one set-based insert.
  A new reading of RBI's page versions only paragraphs whose words differ; it never deletes a paragraph the page no
  longer shows, and never undoes an amendment the page hasn't caught up with. `GET /api/documents/{code}?asOn=` now
  shows each paragraph's version valid that day, with the first change after it.
- **Amendments.** `AmendmentGrammar` reads substitute, insert and delete instructions for words, paragraphs, clauses,
  sub-paragraphs, provisos and Explanations; quoted text is never an instruction; a sentence that reads like an
  instruction but can't be read becomes an operation that fails. `AmendmentApplier` applies them to the parent as it
  stood on the day the amendment takes effect and writes what worked as versions from that day. Every operation is a
  row of `amendment_application`: applied, failed (with the reason, nothing changed), pending (no parent text yet, or
  no date fixed) or applied by hand. "Already in the text" counts as applied only on evidence: the paragraph already
  reads exactly so, or RBI's text read after that day has the new words (or no longer has the paragraph to delete);
  otherwise the operation fails and says that the new words are there, for an editor to judge. The job
  `apply-amendments` runs daily, after each import run, and by hand; admins retry or mark operations done by hand.
- **Duties follow the text** (`DutyTextFollowUp`). When a paragraph's current version changes, a duty whose sentence
  is still there word for word is placed again and keeps its check; one whose sentence is gone or reads otherwise goes
  back to "to check", and a checked one gets a review row (`reopen`, reason `rbi_text_changed` or `amendment_applied`):
  the editor's verdict is never silently undone, and their locked words stay. Its label drops (an AI duty to AI draft;
  an editor's line shows unchecked), so it leaves the CSV and the calendar until checked again. A duty whose every
  paragraph was deleted is retired from the amendment's day.
- **Successors** (`SuccessorRules`, `obligation_successor`). For a retired duty the rules look among the live duties of
  the successor documents (the document that ended it, RBI's withdrawn list and repeal annexes, documents that repeal
  or replace it, or for a deleted paragraph its own document): same RBI sentence is "carried into", close words
  "changed in", none "unknown" (an editor decides) or, for a deleted paragraph, "dropped by RBI". Editors' answers are
  final. Views, the changes CSV ("Replaced by"), the weekly email and cancelled calendar events show where it went.
- **For later work** a `ParagraphVersionsChanged` event is published after each change commits.

## What it costs

A second copy of every paragraph's text (one version each to start; a few more per year). The grammar reads RBI's
common wordings only: renumbering, "wherever they occur in these Directions" across paragraphs, tables and unusual
wordings fail and wait for an editor, which on real data will be a steady list on the Amendments page. Text stored
before versions existed is assumed valid from the issue date, though a consolidated text may already hold later
changes; for such text most amendment operations will be "already in the text" (RBI's page read after them) or fail
with the hint that the new words are there. Paragraphs are matched by chapter and number, so a renumbering reads as a
deletion and an insertion. Following duties by paragraph number may check (not change) a duty of a same-numbered
paragraph in another chapter. Duties of other documents that quote a changed paragraph are checked by the morning trust
check, not here.

## Safeguards added in review (29 December 2026)

A wrong change to RBI's words is worse than a failed one, so the grammar and the applier now refuse to guess:

- Old words are matched as whole words: "ten" is never found inside "often", nor "5" inside "15".
- Old words that stand more than once in the paragraph (or the named part) are changed at every place only when the
  amendment says "wherever they occur" (or "at both places"); otherwise the operation fails. An insert next to words
  that stand twice fails too.
- "Paragraph 2 of Annex I" is the annex's paragraph 2, never the main text's; a paragraph of a Part, Section,
  Schedule, Form or Table is recorded as unread.
- The paragraph named by one sentence is carried to the instructions after it only within the same numbered item, and
  never to words changed "wherever they occur in these Directions".
- An amendment with several parents is never applied to one of them by guess: it fails with "can't tell which".
- An operation once applied (or applied by hand) is never applied again, even if the grammar later reads it otherwise.
- A duty is retired for a deleted paragraph only when none of the paragraphs it cites is still in the text (the "2"
  of another chapter, for instance); otherwise it is followed as a changed one. Re-placing its sentence keeps an
  address the editor set.
- Version addresses are numbered within the document's chapter code, so two chapters stored with the same code can't
  break V67's backfill on the unique index of open versions.

## When to revisit

When clause addresses (E1) store clause spans: `ClauseLocator` should use them. When editors mark many operations
"applied by hand" for the same wording: add it to the grammar. When a source publishes RBI's text with paragraph ids
that survive renumbering.
