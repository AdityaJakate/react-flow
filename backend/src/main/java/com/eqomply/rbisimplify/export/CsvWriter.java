package com.eqomply.rbisimplify.export;

import java.util.List;

/**
 * Writes rows as CSV that Excel opens cleanly: UTF-8 with a byte order mark, RFC 4180 quoting and CRLF line ends.
 * A cell that a spreadsheet would run as a formula (starting with =, +, -, @, a tab or a carriage return) gets a
 * leading apostrophe, so an exported duty can never become a formula. Pure.
 */
public final class CsvWriter {
    private CsvWriter() {}

    public static final String BOM = "\uFEFF";
    private static final String CRLF = "\r\n";

    /** Rows of cells, each row on its own line. A null cell is written empty. */
    public static String write(List<List<String>> rows) {
        StringBuilder out = new StringBuilder(BOM);
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) out.append(',');
                out.append(cell(row.get(i)));
            }
            out.append(CRLF);
        }
        return out.toString();
    }

    /** One cell: guarded against formulas, then quoted when it holds a comma, a quote or a line break. */
    static String cell(String value) {
        if (value == null || value.isEmpty()) return "";
        String v = startsLikeFormula(value) ? "'" + value : value;
        boolean quote = v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0;
        return quote ? '"' + v.replace("\"", "\"\"") + '"' : v;
    }

    static boolean startsLikeFormula(String v) {
        char c = v.charAt(0);
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }
}
