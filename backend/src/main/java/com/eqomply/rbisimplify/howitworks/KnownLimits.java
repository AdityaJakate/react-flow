package com.eqomply.rbisimplify.howitworks;

import java.util.List;

/**
 * What the app as a whole can't do, for the admin's How it works page. Each line is true of the code and of the
 * decisions in docs/decisions; change it when they change. Limits of one parser live with that parser.
 */
final class KnownLimits {
    private KnownLimits() {}

    static final List<String> ALL = List.of(
            "Duties written by AI are shown as written by AI and not checked until an editor reviews them. Readers see that label.",
            "Only quotes found in RBI's own text are shown. A quote whose paragraphs aren't stored yet stays hidden until they are.",
            "A due date that RBI's text doesn't state stays undated. Nothing is guessed, and nothing undated is shown as ongoing.",
            "The AI due date pass keeps a due wording only when it is found word for word in RBI's text, and it never changes a reviewed duty or one an editor sorted.",
            "Duty types, functions, links to RBI returns and FAQ links marked \"our mapping\" are our keyword rules, not RBI's own reading.",
            "Who a document covers is read from RBI's text only when it names entity types. Otherwise an editor sets it.",
            "New notifications read from RBI's pages are on the reader pages straight away, before any editor has looked at them.",
            "Text an editor wrote is never replaced by RBI's page, and an editor's rule for who a duty covers stays until an editor changes it.",
            "The weekly email sends nothing while the trust gate is not met, or while mail isn't set up on the server.",
            "Click totals are daily totals only: no visitor ID, IP address or time of a click is stored. Someone who comes back on three days counts as three people, and the numbers are a guide, not an audit.",
            "The entity type in click totals is the one the visitor picked in their own browser. It is not checked.",
            "Job run history is kept in memory, so it starts empty each time the server restarts.",
            "Nothing scheduled reads RBI's site or spends AI credits in dev mode. Every job still runs from Run now.");
}
