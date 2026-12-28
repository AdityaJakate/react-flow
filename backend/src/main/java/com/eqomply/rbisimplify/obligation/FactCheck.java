package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks that every figure in an AI line is in RBI's text: amounts ("₹5 crore", "Rs. 50 lakh"), percentages
 * ("15 per cent", "15%"), dates ("March 31, 2027", "31.03.2027"), time spans ("14 days", "fourteen days"), section and
 * paragraph references ("section 35A", "paragraph 8(i)") and any other number. "Rs." and "₹" are the same, "per cent"
 * is "%", number words are numbers, and an amount is compared by its value, so "₹1 crore" equals "Rs. 100 lakh". No AI.
 * Pure.
 */
public final class FactCheck {
    private FactCheck() {}

    public enum Status {
        /** Every figure is in the text (or the line has none). */
        MATCH,
        /** At least one figure is not in the text. */
        MISMATCH,
        /** There is no text to check against. */
        NO_SOURCE
    }

    /** {@code missing}: the figures not found, as the line writes them. */
    public record Result(Status status, List<String> missing) {
        public Boolean passed() { return status == Status.NO_SOURCE ? null : status == Status.MATCH; }
    }

    /** One figure: its kind, a key two writings of the same figure share, and how the line wrote it. */
    record Fact(String kind, String key, String text) {}

    private static final int I = Pattern.CASE_INSENSITIVE;
    private static final String WORD_NUMBERS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen"
            + "|sixteen|seventeen|eighteen|nineteen|twenty|twenty-one|twenty-five|thirty|forty|forty-five|fifty|sixty|seventy|eighty|ninety|hundred";
    private static final String NUM = "(\\d[\\d,]*(?:\\.\\d+)?|" + WORD_NUMBERS + ")";
    private static final String MONTH = "(january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)\\.?";

    private static final Pattern AMOUNT_SYMBOL = Pattern.compile(
            "(?:₹|\\brs\\.?|\\binr\\b)\\s*(\\d[\\d,]*(?:\\.\\d+)?)(?:\\s*(crores?|cr\\b\\.?|lakhs?|lacs?|lac\\b|million|billion|thousand))?", I);
    private static final Pattern AMOUNT_UNIT = Pattern.compile("\\b(\\d[\\d,]*(?:\\.\\d+)?)\\s*(crores?|lakhs?|lacs?)\\b", I);
    private static final Pattern PERCENT = Pattern.compile("\\b" + NUM + "\\s*(?:%|per\\s*cent\\b|percent\\b|pc\\b)", I);
    private static final Pattern DATE_DMY = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+" + MONTH + ",?\\s+(\\d{4})\\b", I);
    private static final Pattern DATE_MDY = Pattern.compile("\\b" + MONTH + "\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b", I);
    private static final Pattern DATE_NUMERIC = Pattern.compile("\\b(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})\\b");
    private static final Pattern DATE_ISO = Pattern.compile("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b");
    private static final Pattern SPAN = Pattern.compile("\\b" + NUM
            + "\\s+(calendar\\s+|working\\s+|business\\s+|clear\\s+)?(days?|weeks?|fortnights?|months?|years?|hours?)\\b", I);
    private static final Pattern SECTION = Pattern.compile("\\b(?:section|sec\\.|u/s)\\s*(\\d+[a-z]{0,3}(?:\\s*\\(\\w{1,5}\\))*)", I);
    private static final Pattern PARAGRAPH = Pattern.compile(
            "\\b(?:paragraphs?|paras?\\.?)\\s+(\\d{1,3}[a-z]{0,2}(?:\\.\\d{1,3})*(?:\\s*\\([^()]{1,6}\\))*)", I);
    private static final Pattern NUMBER = Pattern.compile("(?<![\\w.])(\\d[\\d,]*(?:\\.\\d+)?)(?![\\w])");
    private static final Pattern NUMBER_WORD = Pattern.compile("\\b(" + WORD_NUMBERS + ")\\b", I);

    private static final Map<String, Integer> WORDS = new HashMap<>();
    static {
        String[] w = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
                "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty"};
        for (int i = 0; i < w.length; i++) WORDS.put(w[i], i + 1);
        WORDS.put("twenty-one", 21); WORDS.put("twenty-five", 25); WORDS.put("thirty", 30); WORDS.put("forty", 40);
        WORDS.put("forty-five", 45); WORDS.put("fifty", 50); WORDS.put("sixty", 60); WORDS.put("seventy", 70);
        WORDS.put("eighty", 80); WORDS.put("ninety", 90); WORDS.put("hundred", 100);
    }

    /**
     * @param lines      the AI's words: title, plain line, due text (nulls skipped)
     * @param source     RBI's text the line cites; null or blank gives NO_SOURCE
     * @param citedParas the paragraph numbers the line cites ("12", "IV/2"): a reference to one of them counts as found,
     *                   since a line may name the paragraph it comes from
     */
    public static Result check(List<String> lines, String source, Collection<String> citedParas) {
        if (source == null || source.isBlank()) return new Result(Status.NO_SOURCE, List.of());
        List<Fact> claimed = new ArrayList<>();
        for (String l : lines) if (l != null && !l.isBlank()) claimed.addAll(facts(l));
        if (claimed.isEmpty()) return new Result(Status.MATCH, List.of());
        List<Fact> found = facts(source);
        Set<String> keys = new HashSet<>();
        Set<String> numbers = new HashSet<>(numbersIn(source, found));
        for (Fact f : found) keys.add(f.key());
        Set<String> cited = new HashSet<>();
        for (String c : citedParas == null ? List.<String>of() : citedParas) {
            String k = ParagraphIndex.key(c);
            if (k.contains("/")) k = k.substring(k.indexOf('/') + 1);
            cited.add(k.replace(" ", ""));
            cited.add(k.replaceAll("\\(.*$", "").strip());
        }
        LinkedHashSet<String> missing = new LinkedHashSet<>();
        for (Fact f : claimed) {
            boolean ok = switch (f.kind()) {
                case "number" -> numbers.contains(f.key().substring("number:".length())) || cited.contains(f.key().substring("number:".length()));
                case "para" -> keys.contains(f.key()) || cited.contains(f.key().substring("para:".length()))
                        || cited.contains(f.key().substring("para:".length()).replaceAll("\\(.*$", ""));
                default -> keys.contains(f.key());
            };
            if (!ok) missing.add(f.text());
        }
        return missing.isEmpty() ? new Result(Status.MATCH, List.of()) : new Result(Status.MISMATCH, List.copyOf(missing));
    }

    /** {@link #check} of one line. */
    public static Result check(String line, String source) {
        return check(Collections.singletonList(line), source, List.of());
    }

    /**
     * The figures in a text as compared values ("amount:5000000", "date:2027-03-31", "span:14:days", "section:35a",
     * "para:8(i)", "number:3"), so that two wordings of the same figure are equal: for telling whether an editor's change
     * changes a number or date.
     */
    public static Set<String> keys(String text) {
        if (text == null || text.isBlank()) return Set.of();
        Set<String> out = new TreeSet<>();
        for (Fact f : facts(text)) out.add(f.key());
        return out;
    }

    /** Every figure in the text, the longest reading first: "₹5 crore" is an amount, not the number 5 as well. */
    static List<Fact> facts(String text) {
        List<Fact> out = new ArrayList<>();
        boolean[] used = new boolean[text.length()];
        take(text, AMOUNT_SYMBOL, used, out, m -> amount(m.group(1), m.group(2)));
        take(text, AMOUNT_UNIT, used, out, m -> amount(m.group(1), m.group(2)));
        take(text, PERCENT, used, out, m -> "percent:" + number(m.group(1)));
        take(text, DATE_DMY, used, out, m -> date(m.group(3), month(m.group(2)), m.group(1)));
        take(text, DATE_MDY, used, out, m -> date(m.group(3), month(m.group(1)), m.group(2)));
        take(text, DATE_ISO, used, out, m -> date(m.group(1), Integer.parseInt(m.group(2)), m.group(3)));
        take(text, DATE_NUMERIC, used, out, m -> date(m.group(3), Integer.parseInt(m.group(2)), m.group(1)));
        take(text, SPAN, used, out, m -> span(m.group(1), m.group(2), m.group(3)));
        take(text, SECTION, used, out, m -> "section:" + m.group(1).toLowerCase(Locale.ROOT).replace(" ", ""));
        take(text, PARAGRAPH, used, out, m -> "para:" + m.group(1).toLowerCase(Locale.ROOT).replace(" ", ""));
        take(text, NUMBER, used, out, m -> "number:" + number(m.group(1)));
        return out;
    }

    private interface Key { String of(Matcher m); }

    private static void take(String text, Pattern p, boolean[] used, List<Fact> out, Key key) {
        Matcher m = p.matcher(text);
        while (m.find()) {
            boolean free = true;
            for (int i = m.start(); i < m.end(); i++) if (used[i]) { free = false; break; }
            if (!free) continue;
            String k = key.of(m);
            if (k == null) continue;
            for (int i = m.start(); i < m.end(); i++) used[i] = true;
            out.add(new Fact(k.substring(0, k.indexOf(':')), k, m.group().strip()));
        }
    }

    /** Every number written in the text, in digits or words, as {@link #number} writes it. */
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private static Set<String> numbersIn(String text, List<Fact> facts) {
        Set<String> out = new HashSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) out.add(number(m.group(1)));
        Matcher w = NUMBER_WORD.matcher(text);
        while (w.find()) out.add(number(w.group(1)));
        // "2026-27" holds 2026 and 27; "6(1)" holds 6 and 1.
        Matcher d = DIGITS.matcher(text);
        while (d.find()) out.add(number(d.group()));
        for (Fact f : facts) if (f.kind().equals("amount")) out.add(f.key().substring("amount:".length()));
        return out;
    }

    /** "1,50,000" and "150000.0" are "150000"; "fourteen" is "14". */
    static String number(String raw) {
        String r = raw.toLowerCase(Locale.ROOT).strip();
        Integer w = WORDS.get(r);
        if (w != null) return String.valueOf(w);
        try {
            return new BigDecimal(r.replace(",", "")).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return r;
        }
    }

    private static String amount(String raw, String unit) {
        BigDecimal v;
        try { v = new BigDecimal(raw.replace(",", "")); } catch (NumberFormatException e) { return null; }
        String u = unit == null ? "" : unit.toLowerCase(Locale.ROOT).replace(".", "");
        BigDecimal times = switch (u) {
            case "crore", "crores", "cr" -> new BigDecimal("10000000");
            case "lakh", "lakhs", "lac", "lacs" -> new BigDecimal("100000");
            case "million" -> new BigDecimal("1000000");
            case "billion" -> new BigDecimal("1000000000");
            case "thousand" -> new BigDecimal("1000");
            default -> BigDecimal.ONE;
        };
        return "amount:" + v.multiply(times).stripTrailingZeros().toPlainString();
    }

    private static String span(String n, String qualifier, String unit) {
        String u = unit.toLowerCase(Locale.ROOT);
        if (u.endsWith("s")) u = u.substring(0, u.length() - 1);
        String q = qualifier == null ? "" : qualifier.strip().toLowerCase(Locale.ROOT);
        if (q.equals("calendar") || q.equals("clear")) q = "";
        if (q.equals("business")) q = "working";
        return "span:" + number(n) + " " + (q.isEmpty() ? "" : q + " ") + u;
    }

    private static int month(String m) {
        String t = m.toLowerCase(Locale.ROOT).replace(".", "");
        for (Month x : Month.values()) if (x.name().toLowerCase(Locale.ROOT).startsWith(t.length() > 3 ? t.substring(0, 3) : t)) return x.getValue();
        return 0;
    }

    private static String date(String year, int month, String day) {
        try {
            return "date:" + LocalDate.of(Integer.parseInt(year), month, Integer.parseInt(day));
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(37)
    public static final class Description extends PartDescription {
        public Description() {
            super("fact-check", "Figures check",
                    "Simplify with AI, the morning trust check and the re-anchor job: every AI duty and every AI summary sentence.",
                    List.of(
                            "Every amount, percentage, date, time span, section or paragraph reference and other number in a duty's title, plain line and due wording must be in RBI's text of the paragraphs it cites.",
                            "\"Rs.\", \"INR\" and \"₹\" are the same, and an amount is compared by its value: \"₹1 crore\" is \"Rs. 100 lakh\".",
                            "\"per cent\" is \"%\", and number words are numbers: \"fourteen days\" is \"14 days\".",
                            "A time span keeps its kind: \"14 working days\" is not \"14 days\".",
                            "Dates are compared as dates, however they are written: \"March 31, 2027\", \"31 March 2027\", \"31.03.2027\".",
                            "A reference to the paragraph the duty cites counts as found, since a line may name where it comes from.",
                            "When RBI's paragraph text isn't stored, the duty's stored quote is checked instead; with neither, the result is \"can't check\".",
                            "Each AI summary sentence is checked the same way against the paragraphs it cites. A sentence with no citation, or with a figure not found, keeps the summary marked as an AI draft."),
                    List.of(
                            "It checks that a figure is there, not that it is used the same way: \"5% of deposits\" and \"5% of loans\" both pass.",
                            "\"A fortnight\" or \"one month\" written for \"14 days\" or \"30 days\" fail, even when they mean the same.",
                            "A number word other than these (one to twenty, twenty-one, twenty-five, thirty to ninety by tens, forty-five, hundred) is not read."));
        }
    }
}
