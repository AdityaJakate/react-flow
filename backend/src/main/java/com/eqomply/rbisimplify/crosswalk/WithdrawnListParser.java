package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads RBI's list of withdrawn circulars (NotificationUserWithdrawnCircular.aspx). Pure: HTML in, rows out.
 * <p>
 * The page holds one table per section, each after a heading such as "Circulars Withdrawn by the Department of
 * Regulation"; the page shows one at a time, but all three are in its HTML. A table counts when its header row names
 * at least a title ("Circular Name/Title" or "Subject") and a "Date". Columns are found by their header, so a column
 * RBI adds or moves doesn't shift the others. Its section is the nearest heading before it, or, without one, the shape
 * of its columns. RBI's text is kept as the page shows it; only runs of spaces are collapsed.
 */
public final class WithdrawnListParser {
    private WithdrawnListParser() {}

    private static final Pattern LINK_ID = Pattern.compile("(?i)[?&]id=(\\d{1,18})");
    private static final Pattern SERIAL = Pattern.compile("^(\\d{1,6})\\.?$");
    private static final Pattern SECTION_HEADING = Pattern.compile("(?i)^circulars withdrawn\\b.*");

    enum Column { SERIAL, NUMBER, TITLE, DATE, DEPARTMENT }

    /** The columns of one table's header row, by position, and how RBI words its title column. */
    record Header(int rowIndex, Map<Column, Integer> columns, String titleHeader) {
        boolean has(Column c) { return columns.containsKey(c); }
    }

    /** Every row of every section table on the page, in the page's order. {@code pageUrl} makes links absolute. */
    public static List<WithdrawnCircular> parse(String html, String pageUrl) {
        Document page = Jsoup.parse(html, pageUrl == null ? "" : pageUrl);
        List<WithdrawnCircular> rows = new ArrayList<>();
        WithdrawnListSection lastHeading = null;
        for (Element e : page.getAllElements()) {
            Optional<WithdrawnListSection> named = headingSection(e);
            if (named.isPresent()) { lastHeading = named.get(); continue; }
            if (!"table".equals(e.normalName())) continue;
            List<Element> trs = ownRows(e);
            Optional<Header> header = header(trs);
            if (header.isEmpty()) continue;
            WithdrawnListSection section = lastHeading != null ? lastHeading : sectionByShape(header.get());
            if (section == null) continue;
            rows.addAll(rows(trs, header.get(), section));
        }
        return rows;
    }

    /** A section heading: an element whose own words start "Circulars Withdrawn" and name one section. */
    static Optional<WithdrawnListSection> headingSection(Element e) {
        String own = clean(e.ownText());
        if (own == null || !SECTION_HEADING.matcher(own).matches()) return Optional.empty();
        return WithdrawnListSection.fromHeading(own);
    }

    /** The section a table without a heading belongs to, from its columns: RRA 2.0 names departments, not numbers. */
    static WithdrawnListSection sectionByShape(Header h) {
        if (!h.has(Column.NUMBER)) return h.has(Column.DEPARTMENT) ? WithdrawnListSection.RRA_2_0 : null;
        return h.titleHeader().contains("subject") ? WithdrawnListSection.SUPERVISION : WithdrawnListSection.REGULATION;
    }

    /** The table's own rows, not those of a table inside one of its cells. */
    private static List<Element> ownRows(Element table) {
        List<Element> out = new ArrayList<>();
        for (Element child : table.children()) {
            if ("tr".equals(child.normalName())) out.add(child);
            else if (List.of("thead", "tbody", "tfoot").contains(child.normalName()))
                for (Element tr : child.children()) if ("tr".equals(tr.normalName())) out.add(tr);
        }
        return out;
    }

    private static Optional<Header> header(List<Element> trs) {
        for (int i = 0; i < trs.size(); i++) {
            Map<Column, Integer> columns = new EnumMap<>(Column.class);
            String titleHeader = "";
            List<Element> cells = cells(trs.get(i));
            for (int c = 0; c < cells.size(); c++) {
                String words = headerWords(cells.get(c).text());
                Column column = column(words);
                if (column != null && !columns.containsKey(column)) {
                    columns.put(column, c);
                    if (column == Column.TITLE) titleHeader = words;
                }
            }
            if (columns.containsKey(Column.TITLE) && columns.containsKey(Column.DATE)) return Optional.of(new Header(i, columns, titleHeader));
        }
        return Optional.empty();
    }

    /** "S No." and "Sr. No." are the serial; "Circular Name/Title" and "Subject" the title. */
    private static Column column(String words) {
        return switch (words) {
            case "sno", "srno", "slno", "serialno" -> Column.SERIAL;
            case "circularnumber", "circularno", "number" -> Column.NUMBER;
            case "circularnametitle", "circularname", "title", "subject" -> Column.TITLE;
            case "date" -> Column.DATE;
            case "department" -> Column.DEPARTMENT;
            default -> null;
        };
    }

    private static List<WithdrawnCircular> rows(List<Element> trs, Header h, WithdrawnListSection section) {
        List<WithdrawnCircular> out = new ArrayList<>();
        int needed = h.columns().values().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        int place = 0;
        for (Element tr : trs.subList(h.rowIndex() + 1, trs.size())) {
            List<Element> cells = cells(tr);
            if (cells.size() < needed) continue;
            String refNo = text(cells, h, Column.NUMBER);
            String title = text(cells, h, Column.TITLE);
            if (refNo == null && title == null) continue;
            place++;
            Integer serial = h.has(Column.SERIAL) ? serial(text(cells, h, Column.SERIAL)) : Integer.valueOf(place);
            String dateText = text(cells, h, Column.DATE);
            String url = link(tr);
            out.add(new WithdrawnCircular(section, serial, refNo, title,
                    dateText == null ? null : RbiDates.firstDate(dateText).orElse(null),
                    text(cells, h, Column.DEPARTMENT), url, linkId(url)));
        }
        return out;
    }

    private static List<Element> cells(Element tr) {
        List<Element> cells = new ArrayList<>();
        for (Element c : tr.children()) if ("td".equals(c.normalName()) || "th".equals(c.normalName())) cells.add(c);
        return cells;
    }

    private static String text(List<Element> cells, Header h, Column c) {
        Integer i = h.columns().get(c);
        return i == null ? null : clean(cells.get(i).text());
    }

    private static Integer serial(String text) {
        if (text == null) return null;
        Matcher m = SERIAL.matcher(text);
        return m.matches() ? Integer.valueOf(m.group(1)) : null;
    }

    /** The row's first real link, made absolute. */
    private static String link(Element tr) {
        for (Element a : tr.select("a[href]")) {
            String href = a.attr("href").strip();
            if (href.isEmpty() || href.startsWith("#") || href.toLowerCase(Locale.ROOT).startsWith("javascript:")) continue;
            String abs = a.absUrl("href");
            return abs.isEmpty() ? href : abs;
        }
        return null;
    }

    static Long linkId(String url) {
        if (url == null) return null;
        Matcher m = LINK_ID.matcher(url);
        return m.find() ? Long.valueOf(m.group(1)) : null;
    }

    private static String headerWords(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    /** Collapses runs of spaces (non-breaking ones too); null when nothing is left. */
    static String clean(String text) {
        if (text == null) return null;
        String t = text.replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
        return t.isEmpty() ? null : t;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(20)
    public static final class Description extends PartDescription {
        public Description() {
            super("withdrawn-list-parser", "RBI's list of withdrawn circulars",
                    "Read RBI's pages: the withdrawn circulars step, which fills where old circulars went.",
                    List.of(
                            "Every table whose header row names a title (\"Circular Name/Title\" or \"Subject\") and a \"Date\" is read.",
                            "Each column is found by its header, so a column that RBI adds or moves doesn't shift the others.",
                            "A table belongs to the nearest heading before it that starts \"Circulars Withdrawn\". Without one, its columns tell which section it is.",
                            "For each row it keeps the circular number, title, date, department and the row's first link, as the page shows them."),
                    List.of(
                            "A table without both a title column and a date column is skipped.",
                            "A row with fewer cells than the header needs is skipped.",
                            "The list says that a circular was withdrawn. It doesn't say which paragraph of which new Direction took its place."));
        }
    }
}
