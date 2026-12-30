package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.IndependenceLine;
import com.eqomply.rbisimplify.digest.Digest.DocumentChanges;
import com.eqomply.rbisimplify.digest.Digest.DueItem;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.SourceTagText;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The words of the two emails: the confirm link, and the weekly digest. Plain text with the same in simple HTML. Pure. */
public final class DigestEmails {
    private DigestEmails() {}

    static final String KEEP_LINE = "We keep only your email address and your setup answers.";
    static final String CONFIRM_SUBJECT = "Confirm your weekly RBI Simplify email";

    /** @param confirmPageUrl the site's confirm page for this sign-up, where the reader presses Confirm */
    public static OutgoingMail confirm(String to, String entityTypeName, String confirmPageUrl, LocalDate textReadOn) {
        String who = entityTypeName == null ? "" : " for " + entityTypeName;
        List<String> lines = List.of(
                "Someone, we hope you, asked for a weekly email about RBI rules" + who + ".",
                "To start it, open this link within 7 days and press Confirm:",
                confirmPageUrl,
                "If you didn't ask for it, ignore this email: nothing more is sent and the address is deleted after 7 days.",
                KEEP_LINE + " Every email has a link that stops them.",
                IndependenceLine.text(textReadOn));
        StringBuilder html = new StringBuilder(head());
        html.append(p(lines.get(0))).append(p(lines.get(1)))
            .append("<p><a href=\"").append(attr(confirmPageUrl)).append("\">Start my weekly email</a></p>")
            .append(p(lines.get(3))).append(p(lines.get(4))).append(small(lines.get(5))).append(tail());
        return new OutgoingMail(to, CONFIRM_SUBJECT, String.join("\n\n", lines) + "\n", html.toString(), Map.of());
    }

    /**
     * @param stopPageUrl the site's stop page for this reader (the link in the email: it changes nothing until the
     *                    reader presses Stop, so a mail scanner opening it stops nothing)
     * @param oneClickUrl the API's RFC 8058 one-click address, for the List-Unsubscribe header only
     */
    public static OutgoingMail digest(String to, Digest d, String stopPageUrl, String oneClickUrl) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("List-Unsubscribe", "<" + oneClickUrl + ">");
        headers.put("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
        return new OutgoingMail(to, subject(d), text(d, stopPageUrl), html(d, stopPageUrl), headers);
    }

    static String subject(Digest d) {
        List<String> parts = new ArrayList<>();
        if (!d.changes().isEmpty()) parts.add(count(d.changes().size(), "document", "documents") + " changed your register");
        int due = d.due().size() + d.dueMore();
        if (due > 0) parts.add(count(due, "duty", "duties") + " due in 30 days");
        String who = d.entityTypeName() == null ? "" : " for " + d.entityTypeName();
        return "RBI Simplify weekly" + who + ": " + String.join(", ", parts);
    }

    static String heading(Digest d) {
        String who = d.entityTypeName() == null ? "" : " for " + d.entityTypeName();
        return "RBI Simplify weekly email" + who + ", " + DueText.date(d.today());
    }

    static String changeLine(DocumentChanges c) {
        List<String> parts = new ArrayList<>();
        if (c.added() > 0) parts.add(count(c.added(), "duty", "duties") + " added");
        if (c.changed() > 0) parts.add(c.changed() + " changed");
        if (c.retired() > 0) parts.add(c.retired() + " no longer apply");
        return c.documentTitle() + ": " + String.join(", ", parts);
    }

    static final String RETIRED_HEADING = "No longer apply, and where they went";

    /** "Report frauds within 14 days (Fraud Directions): Carried into ai-md-2-7 (Report frauds within 7 days)." */
    static String retiredLine(Digest.RetiredItem r) {
        return r.title() + (r.documentTitle() == null ? "" : " (" + r.documentTitle() + ")") + ": " + r.line();
    }

    static String dueLine(DueItem i) {
        String where = i.documentTitle() + (i.para() == null || i.para().isBlank() ? "" : ", para " + i.para());
        return DueText.date(i.on()) + ": " + i.title() + " (" + where + "). " + i.source() + ".";
    }

    private static String text(Digest d, String stopPageUrl) {
        StringBuilder t = new StringBuilder(heading(d)).append("\n\n");
        t.append("What changed since your last email\n");
        if (d.changes().isEmpty()) t.append("No changes to your register.\n");
        for (DocumentChanges c : d.changes()) t.append("- ").append(changeLine(c)).append("\n  ").append(c.url()).append('\n');
        if (d.changesCut()) t.append("There are more changes than fit here: see ").append(d.siteUrl()).append("/overview\n");
        if (!d.retired().isEmpty()) {
            t.append('\n').append(RETIRED_HEADING).append('\n');
            for (Digest.RetiredItem r : d.retired()) {
                t.append("- ").append(retiredLine(r)).append('\n');
                if (r.url() != null) t.append("  ").append(r.url()).append('\n');
            }
            if (d.retiredMore() > 0) t.append("And ").append(d.retiredMore()).append(" more: ").append(d.siteUrl()).append("/overview\n");
        }
        t.append("\nDue in the next 30 days\n");
        if (d.due().isEmpty()) t.append("Nothing with an exact date falls due in the next 30 days.\n");
        for (DueItem i : d.due()) t.append("- ").append(dueLine(i)).append("\n  ").append(i.url()).append('\n');
        if (d.dueMore() > 0) t.append("And ").append(d.dueMore()).append(" more: ").append(d.siteUrl()).append("/obligations\n");
        if (d.dueLeftOut() > 0) t.append('\n').append(leftOutLine(d.dueLeftOut())).append('\n');
        if (d.incompleteLeftOut() > 0) t.append('\n').append(incompleteLine(d.incompleteLeftOut())).append('\n');
        t.append('\n').append(CHECK_LINE).append("\n\n");
        t.append(IndependenceLine.text(d.textReadOn())).append('\n');
        t.append("Stop these emails: ").append(stopPageUrl).append('\n');
        t.append(KEEP_LINE).append('\n');
        return t.toString();
    }

    private static String html(Digest d, String stopPageUrl) {
        StringBuilder h = new StringBuilder(head());
        h.append("<h1 style=\"font-size:18px\">").append(esc(heading(d))).append("</h1>");
        h.append("<h2 style=\"font-size:16px\">What changed since your last email</h2>");
        if (d.changes().isEmpty()) h.append(p("No changes to your register."));
        else {
            h.append("<ul>");
            for (DocumentChanges c : d.changes()) h.append("<li>").append(link(c.url(), changeLine(c))).append("</li>");
            h.append("</ul>");
        }
        if (d.changesCut()) h.append("<p>There are more changes than fit here: ").append(link(d.siteUrl() + "/overview", "see the overview")).append("</p>");
        if (!d.retired().isEmpty()) {
            h.append("<h2 style=\"font-size:16px\">").append(esc(RETIRED_HEADING)).append("</h2><ul>");
            for (Digest.RetiredItem r : d.retired()) h.append("<li>").append(link(r.url(), retiredLine(r))).append("</li>");
            h.append("</ul>");
            if (d.retiredMore() > 0) h.append("<p>").append(link(d.siteUrl() + "/overview", "And " + d.retiredMore() + " more")).append("</p>");
        }
        h.append("<h2 style=\"font-size:16px\">Due in the next 30 days</h2>");
        if (d.due().isEmpty()) h.append(p("Nothing with an exact date falls due in the next 30 days."));
        else {
            h.append("<ul>");
            for (DueItem i : d.due()) h.append("<li>").append(link(i.url(), dueLine(i))).append("</li>");
            h.append("</ul>");
        }
        if (d.dueMore() > 0) h.append("<p>").append(link(d.siteUrl() + "/obligations", "And " + d.dueMore() + " more")).append("</p>");
        if (d.dueLeftOut() > 0) h.append(p(leftOutLine(d.dueLeftOut())));
        if (d.incompleteLeftOut() > 0) h.append(p(incompleteLine(d.incompleteLeftOut())));
        h.append(p(CHECK_LINE));
        h.append(small(IndependenceLine.text(d.textReadOn())));
        h.append("<p style=\"font-size:12px\">").append(link(stopPageUrl, "Stop these emails")).append(". ")
         .append(esc(KEEP_LINE)).append("</p>");
        return h.append(tail()).toString();
    }

    /** What every weekly email says about the labels. */
    static final String CHECK_LINE = "AI drafts no check has passed are left out. A duty marked \"" + SourceTagText.AUTO_CHECKED
            + "\" has not been read by a person: check the cited paragraph before you rely on it.";

    /** "2 documents are left out until an editor has checked that no duty in them was missed." */
    static String incompleteLine(int n) {
        return count(n, "document is", "documents are") + " left out until an editor has checked that no duty in "
                + (n == 1 ? "it" : "them") + " was missed.";
    }

    /** "2 AI drafts due in the next 30 days are left out: no automatic check has passed them yet." */
    static String leftOutLine(int n) {
        return count(n, "AI draft", "AI drafts") + " due in the next 30 days " + (n == 1 ? "is" : "are")
                + " left out: no automatic check has passed " + (n == 1 ? "it" : "them") + " yet.";
    }

    private static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    private static String head() {
        return "<!doctype html><html><body style=\"font-family:Arial,sans-serif;line-height:1.5;color:#1a1a1a\">";
    }

    private static String tail() { return "</body></html>"; }

    private static String p(String text) { return "<p>" + esc(text) + "</p>"; }

    private static String small(String text) { return "<p style=\"font-size:12px;color:#555\">" + esc(text) + "</p>"; }

    private static String link(String url, String text) {
        return url == null ? esc(text) : "<a href=\"" + attr(url) + "\">" + esc(text) + "</a>";
    }

    private static String esc(String s) { return HtmlUtils.htmlEscape(s, "UTF-8"); }

    private static String attr(String s) { return HtmlUtils.htmlEscape(s, "UTF-8"); }
}
