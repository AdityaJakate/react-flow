package com.eqomply.rbisimplify.crosswalk;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Finds, in a Direction's stored paragraphs, the list of circulars it repeals ("List of Circulars or part thereof
 * repealed with the issuance of Master Direction", "Annex: Circulars repealed") and returns its rows unchanged. Pure.
 *
 * <p>The RBI import keeps a table as lines of cells joined by " | ". A list starts at a line that names circulars
 * repealed, withdrawn or consolidated; its header row (Sr. No. | Circular No. | Date | Subject) says which cell is
 * which, and without one each cell is read by its shape. The list ends at the first line that is not a table row
 * after rows were read. A circular is "named in" a paragraph when another paragraph of the Direction quotes its number.
 */
public final class RepealAnnexParser {
    private static final Pattern LIST_HEADING = Pattern.compile(
            "\\bcirculars?\\b.{0,120}\\b(repealed|withdrawn|consolidated|superseded)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SERIAL_HEADER = Pattern.compile("^(s|sl|sr)\\.?\\s*no\\.?$|^serial", Pattern.CASE_INSENSITIVE);
    private static final Pattern REF_HEADER = Pattern.compile("circular\\s*(no|number)|ref(erence)?\\.?\\s*no|^number$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_HEADER = Pattern.compile("^date", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_HEADER = Pattern.compile("subject|title|name", Pattern.CASE_INSENSITIVE);
    /** A circular number has a slash or a "No." and a digit: "DBOD.BP.BC.92/C.469-76", "DNBR.PD.CC.No.002". */
    private static final Pattern REF_SHAPE = Pattern.compile("^(?=.*\\d)(?=.*(/|\\bno\\.)).{6,200}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SERIAL_SHAPE = Pattern.compile("^(\\d{1,4})\\.?$");
    private static final String CELL_SEPARATOR = " | ";

    private RepealAnnexParser() {}

    /** The repealed circulars listed in these paragraphs, in the list's order; empty when the text has no such list. */
    public static List<RepealedCircular> parse(List<StoredParagraph> paragraphs) {
        List<Found> found = new ArrayList<>();
        for (int i = 0; i < paragraphs.size(); i++) readList(paragraphs.get(i), i, found);
        if (found.isEmpty()) return List.of();
        List<String> bodyKeys = paragraphs.stream().map(p -> key(p.body())).toList();
        List<RepealedCircular> out = new ArrayList<>();
        for (Found f : found) {
            out.add(new RepealedCircular(f.row.serial(), f.row.refNo(), f.row.date(), f.row.title(),
                    namingParagraph(f.row.refNo(), paragraphs, bodyKeys, f.paragraphIndex)));
        }
        return out;
    }

    private record Found(RepealedCircular row, int paragraphIndex) {}

    private static void readList(StoredParagraph p, int index, List<Found> out) {
        boolean inList = p.heading() != null && LIST_HEADING.matcher(p.heading()).find();
        Columns columns = null;
        boolean rowsRead = false;
        for (String raw : lines(p.body())) {
            String line = raw.strip();
            if (line.isEmpty()) continue;
            boolean tableRow = line.contains(CELL_SEPARATOR);
            if (!tableRow) {
                if (LIST_HEADING.matcher(line).find() && line.length() <= 300) {
                    inList = true; columns = null; rowsRead = false;
                } else if (rowsRead) {
                    inList = false;
                }
                continue;
            }
            if (!inList) continue;
            List<String> cells = cells(line);
            if (columns == null && Columns.isHeader(cells)) { columns = Columns.fromHeader(cells); continue; }
            RepealedCircular row = (columns == null ? Columns.byShape(cells) : columns).row(cells);
            if (row != null) { out.add(new Found(row, index)); rowsRead = true; }
        }
    }

    /** Which cell holds what; -1 when the list has no such column. */
    private record Columns(int serial, int ref, int date, int title) {
        static boolean isHeader(List<String> cells) {
            return cells.stream().anyMatch(c -> REF_HEADER.matcher(c).find())
                    && cells.stream().noneMatch(c -> RbiDates.firstDate(c).isPresent());
        }

        static Columns fromHeader(List<String> cells) {
            return new Columns(first(cells, SERIAL_HEADER), first(cells, REF_HEADER), first(cells, DATE_HEADER), first(cells, TITLE_HEADER));
        }

        /** No header: a whole-number cell is the serial, a date cell the date, a numbered cell the circular, the longest other cell the subject. */
        static Columns byShape(List<String> cells) {
            int serial = -1, ref = -1, date = -1, title = -1;
            for (int i = 0; i < cells.size(); i++) {
                String c = cells.get(i);
                if (serial < 0 && SERIAL_SHAPE.matcher(c).matches()) serial = i;
                else if (date < 0 && RbiDates.exactDate(c).isPresent()) date = i;
                else if (ref < 0 && REF_SHAPE.matcher(c).matches() && !c.contains(" dated ")) ref = i;
                else if (title < 0 || c.length() > cells.get(title).length()) title = i;
            }
            return new Columns(serial, ref, date, title);
        }

        RepealedCircular row(List<String> cells) {
            String refNo = cell(cells, ref);
            String subject = cell(cells, title);
            if (refNo == null && subject == null) return null;
            String dateText = cell(cells, date);
            LocalDate on = dateText == null ? null : RbiDates.firstDate(dateText).orElse(null);
            String serialText = cell(cells, serial);
            Integer n = serialText != null && SERIAL_SHAPE.matcher(serialText).matches()
                    ? Integer.valueOf(SERIAL_SHAPE.matcher(serialText).replaceAll("$1")) : null;
            return new RepealedCircular(n, refNo, on, subject, null);
        }

        private static int first(List<String> cells, Pattern p) {
            for (int i = 0; i < cells.size(); i++) if (p.matcher(cells.get(i)).find()) return i;
            return -1;
        }

        private static String cell(List<String> cells, int i) {
            if (i < 0 || i >= cells.size()) return null;
            String c = cells.get(i).strip();
            return c.isEmpty() ? null : c;
        }
    }

    /** The number of the first other paragraph whose text quotes this circular number; null when none does. */
    private static String namingParagraph(String refNo, List<StoredParagraph> paragraphs, List<String> bodyKeys, int listIndex) {
        String key = key(refNo);
        if (key.length() < 6) return null;
        for (int i = 0; i < paragraphs.size(); i++) {
            String no = paragraphs.get(i).no();
            if (i == listIndex || no == null || no.isBlank()) continue;
            if (bodyKeys.get(i).contains(key)) return no;
        }
        return null;
    }

    /** Letters and digits only, lower case: how a circular number is compared, whatever its spacing and dots. */
    public static String key(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static List<String> cells(String line) {
        List<String> out = new ArrayList<>();
        for (String c : line.split(" \\| ", -1)) out.add(c.strip());
        return out;
    }

    private static List<String> lines(String body) {
        return body == null ? List.of() : List.of(body.split("\n"));
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(50)
    public static final class Description extends PartDescription {
        public Description() {
            super("repeal-annex-parser", "Repeal lists in Master Directions",
                    "The morning crosswalk step, for every published document with RBI's text stored.",
                    List.of(
                            "A list starts at a heading or line that names circulars repealed, withdrawn, consolidated or superseded.",
                            "Its rows are the table rows that follow. A header row (Sr. No. | Circular No. | Date | Subject) says which cell is which. Without one, each cell is read by its shape: a whole number is the serial, a date is the date, a cell with a slash or \"No.\" and a digit is the circular number, and the longest other cell is the subject.",
                            "The list ends at the first line after its rows that is not a table row.",
                            "A circular is \"named in\" a paragraph when another paragraph of the same Direction quotes its number.",
                            "A document's rows are replaced whole each run, so a list that changed or went away is followed."),
                    List.of(
                            "Only lists kept as table rows are read. A list written as sentences is missed.",
                            "Rows are kept as RBI wrote them. A circular number is not checked against RBI's list of withdrawn circulars.",
                            "Which paragraph took a circular's place is known only when another paragraph quotes its number."));
        }
    }
}
