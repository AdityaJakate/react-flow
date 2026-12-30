# 0012: Address duties by clause, read RBI's definitions, carve-outs and PDF annexes, and publish our accuracy

Date: 29 December 2026. Status: accepted. Builds on 0007 (exact sentences), 0009 (review record) and 0011 (versions).
Successors of retired duties, which the phase 3 spec put here, are recorded in 0011.

## Problem

A duty pointed at a whole paragraph ("Para 5") though most of RBI's duties sit in one clause of it ("5(2)(b)", a
proviso, an Explanation). The AI's own sub-clause, when it gave one, was copied into the address unchecked. A word
such as "Board" or "Principal Officer" means what the Preliminary chapter says, so when an amendment changed that
definition, every duty using it changed meaning while its check stayed. A sentence like "This paragraph shall not apply
to Base Layer NBFCs" narrowed who a duty covers, but the register applied the document's rule to all of its duties.
Annexes that RBI links as PDFs (formats, checklists) were never read. And readers had no way to see how accurate the
register is.

## Options considered

1. **Ask the AI** to give clauses, definitions and carve-outs. Fluent, but none of it checkable word for word, and a
   wrong carve-out would silently drop duties from an entity's register.
2. **Rules on RBI's printed structure**, pure and tested on RBI-style text, with an editor confirming anything that
   changes who a duty covers.
3. **Editors only.** Safe, but 22,000 duties.

## Decision and why

Option 2, with editors at the one step that changes the register.

- **Clauses (E1).** `ClauseSpans` reads a paragraph's clauses from RBI's own markers ("(1)", "(a)", "(i)", provisos,
  Explanations) with offsets into the stored text, the same offsets `QuoteSpan` uses, so nothing about quotes changes.
  A citation of a clause resolves to that clause's span when the paragraph has it, and the quote is picked inside it;
  else the address names the innermost clause holding the quote; else only the paragraph. The address never carries a
  clause the text doesn't print. `obligation.clause_label`, `clause_start` and `clause_end` keep it; the re-anchor job
  gives already placed quotes their clause without moving them. Addresses keep the reader form readers already know
  ("Ch IV, 2(1)(b)", "Para 5.1 proviso", "Para 7 Explanation 1", "Annex I, 3"); the frontend reads both that and the
  slash form. Amendments' `ClauseLocator` uses the same spans first. The hand-check scorer keeps citation accuracy at
  paragraph level and adds clause accuracy as a separate measure.
- **Defined terms (E5).** `DefinitionParser` reads '"X" means ...' and its set variants from the Preliminary chapter,
  definitions paragraphs and stored footnotes. Duties link to the terms their quote or plain line uses
  (`obligation_term`). Each definition keeps a fingerprint of its own words, so when RBI's text changes
  (`ParagraphVersionsChanged`) only the duties using a definition whose words changed go back to "to check", with a
  review row (`reopen`, `definition_changed`): an editor's check is never undone silently.
- **Carve-outs (E7).** `CarveOutRules` reads "shall not apply to", "shall apply only to", "Nothing in paragraph X"
  and "Notwithstanding ..., X shall" into who they name (entity types, layers, NBFC types, older class names) and a
  rule. Each governed duty gets a proposal; the register is unchanged and shows "Who it covers may be narrower: see
  para X" until an editor confirms (`POST /api/admin/obligations/{code}/carve-out`). Confirming makes the duty's rule
  its rule and the carve-out's (`applicability_from = carve_out`); turning it down needs a note. Both are review rows.
  When the sentence changes or goes, a confirmed carve-out stops narrowing the duty and is proposed again.
- **Annex PDFs (E2).** Linked annexes are read with Apache PDFBox (Apache License 2.0) into a chapter "Annex <label>"
  of their own, split at numbered lines, versioned like any paragraph. Only RBI's hosts, each redirect checked, 10 MB
  at most; every outcome is kept in `document_annex`, and a failure never stops the import.
- **Public accuracy (E8).** `GET /api/accuracy` publishes the latest hand-check scores, the audit error rate, lines
  by label, the weekly email's checks and this month's reports, worked out at most every 10 minutes, with counts and
  public codes only, and says the hand-checked set was labelled by an AI agent.

## What it costs

Rules read RBI's usual wordings only. Clauses: a proviso on the same line after a list may qualify the whole paragraph
but is read as the last clause's; a series that restarts after a paragraph-level proviso is not read. Definitions:
terms defined by reference to an Act are not read, and matching is by words, so a term used in another sense still
links. Carve-outs: ranges ("paragraphs 5 to 7") and other wordings ("except", "other than") are not read; several
groups are read as any of them, which the editor checks before confirming. Annexes: scanned PDFs give no text, tables
come out as lines. A confirmed carve-out stays until its sentence changes, even if the document's rule changes.

## Safeguards added in review (29 December 2026)

- Clauses: "(i)" after an open "(h)" starts a roman list inside "(h)" when a "(ii)" comes before any "(j)" (and "(j)"
  then follows "(h)"); "(ia)", "(iia)" are clauses inserted after roman ones; a proviso on the line after a clause that
  ends with a colon belongs to that clause.
- Definitions: on a reading no text change caused (the daily job, an AI reading), a definition whose stored words still
  stand in RBI's text was only read differently by the parser, so it is updated without sending duties back. A parser
  change can't reopen thousands of checked duties.
- Carve-outs: confirming keeps the rule the duty had (an editor's or its document's) in `obligation_carve_out.base_rule`
  / `base_from`; a carve-out turned down after confirming, or that RBI's text drops, gives exactly that back, so an
  editor's own rule is never replaced by the document's.
- Annex PDFs: the download streams into a capped buffer and stops the moment it passes 10 MB, whether or not a length
  was declared; each request (body included) has 90 seconds; at most three redirects, each checked against RBI's hosts
  before it is followed. PDFBox keeps at most 32 MB of decoded streams in memory (the rest in a temporary file) and
  reads at most 300 pages. An annex that was too large or had no text is not fetched again.

## When to revisit

When editors turn down many proposals of one wording, tighten that rule. When the golden set's clause accuracy is
measured on a re-anchored register, set a target for it. When RBI publishes annexes as HTML, read those instead of PDFs.
