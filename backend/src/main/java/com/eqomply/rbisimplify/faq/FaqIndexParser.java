package com.eqomply.rbisimplify.faq;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads RBI's FAQ index (https://www.rbi.org.in/Scripts/FAQDisplay.aspx): under each department's heading, one row per
 * FAQ, "Nov 11, 2026 All you wanted to know about NBFCs", linking FAQDisplay.aspx?Id=92. Some rows link only the date
 * to the FAQ page and put the title on a second link (to a PDF); the title is then taken from that link. The
 * department links of the side menu (FAQDisplay.aspx?dId=...) are not FAQs. An FAQ listed twice is kept once.
 */
public final class FaqIndexParser {
    private FaqIndexParser() {}

    private static final Pattern FAQ_LINK = Pattern.compile("FAQDisplay\\.aspx\\?(?:.*&)?Id=(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_DATE = Pattern.compile("^([A-Z][a-z]{2,8}\\.? \\d{1,2}, \\d{4})\\s*");
    private static final Set<String> HEADINGS = Set.of("h2", "h3", "h4", "th");

    public static List<FaqIndexEntry> parse(String html, String url) {
        Document doc = Jsoup.parse(html, url);
        Map<String, FaqIndexEntry> out = new LinkedHashMap<>();
        String department = null;
        for (Element e : doc.body().getAllElements()) {
            if (HEADINGS.contains(e.normalName()) && e.select("a").isEmpty()) {
                String t = e.text().trim();
                if (!t.isEmpty() && !t.equalsIgnoreCase("Frequently Asked Questions")) department = t;
                continue;
            }
            if (!e.normalName().equals("a")) continue;
            Matcher m = FAQ_LINK.matcher(e.attr("href"));
            if (!m.find() || out.containsKey(m.group(1))) continue;
            String text = e.text().trim();
            LocalDate listedOn = null;
            Matcher d = LEADING_DATE.matcher(text);
            if (d.find()) {
                listedOn = RbiDates.exactDate(d.group(1)).orElse(null);
                text = text.substring(d.end()).trim();
            }
            if (text.isEmpty()) text = titleNextTo(e);
            if (text == null || text.isEmpty()) continue;
            out.put(m.group(1), new FaqIndexEntry(m.group(1), text, listedOn, department));
        }
        return new ArrayList<>(out.values());
    }

    /** The text of the next link in the same row (or parent), when the FAQ's own link carries only the date. */
    private static String titleNextTo(Element a) {
        Element row = a.closest("tr");
        Element scope = row != null ? row : a.parent();
        if (scope == null) return null;
        boolean after = false;
        for (Element link : scope.select("a")) {
            if (link == a) { after = true; continue; }
            if (after && !link.text().isBlank() && !FAQ_LINK.matcher(link.attr("href")).find()) return link.text().trim();
        }
        return null;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(25)
    public static final class Description extends PartDescription {
        public Description() {
            super("faq-index-parser", "RBI's list of FAQs",
                    "Read RBI's pages: the FAQ step.",
                    List.of(
                            "Every link to an FAQ page (FAQDisplay.aspx?Id=...) is one FAQ. A date at the start of the link's text is the date RBI listed it.",
                            "When the FAQ's own link holds only the date, the title is the next link in the same row.",
                            "Its department is the nearest heading above it. An FAQ listed twice is kept once.",
                            "The department links of the side menu are not FAQs and are left out."),
                    List.of(
                            "An FAQ with no title on its row is skipped.",
                            "Only dates written like \"Nov 11, 2026\" are read as the date it was listed."));
        }
    }
}
