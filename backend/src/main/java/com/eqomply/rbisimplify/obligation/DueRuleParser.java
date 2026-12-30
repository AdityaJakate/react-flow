package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.common.RbiDates;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads when an obligation is due from the words that state it ("within 14 days of detection", "Quarterly",
 * "By September 30, 2027"). Pure. The rules are tried in order on the due text, then, where that gives no date,
 * on the title and the plain explanation. Anything it cannot read is undated, never "ongoing".
 */
public final class DueRuleParser {
    private DueRuleParser() {}

    static final String DUE_STEP = "Due:";

    private static final int I = Pattern.CASE_INSENSITIVE;
    private static final String NUMBER = "(\\d+|an?|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|thirty|forty-five|sixty|ninety)";
    private static final String MONTH = "(?:january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)";

    private static final Pattern DEADLINE_WORD = Pattern.compile(
            "\\b(?:by|before|not later than|no later than|latest by|on or before|on or prior to|prior to)\\s*(?:the\\s+)?$", I);
    private static final Pattern STARTS_FROM = Pattern.compile("^(?:from|with effect from|w\\.e\\.f\\.?|effective(?: from)?|starting|in force from)\\b", I);
    private static final Pattern RULES_TAKE_EFFECT = Pattern.compile("^(?:apply (?:the|these|this)|follow the)\\b", I);
    private static final Pattern WITHIN = Pattern.compile(
            "\\bwithin\\s+" + NUMBER + "?\\s*(calendar\\s+|working\\s+|business\\s+)?(days?|weeks?|fortnight|months?|years?|hours?|minutes?)\\b"
                    + "(?:\\s+(?:of|from|after)\\s+(.+))?", I);
    private static final Pattern REFERENCE_DATE = Pattern.compile(
            "\\bas (?:on|at)\\s+((?:the\\s+)?(?:\\d{1,2}(?:st|nd|rd|th)?\\s+" + MONTH + "|" + MONTH + "\\s+\\d{1,2}(?:st|nd|rd|th)?)(?:,?\\s+\\d{4})?)", I);
    private static final Pattern EVERY_N_YEARS = Pattern.compile("\\b(?:every|once in|once every|at least every|at least once in)\\s+(?:\\d+|two|three|four|five|ten)\\b[^.;]*\\byears?\\b", I);
    private static final Pattern EVERY_WEEKDAY = Pattern.compile("\\b(?:every|each)\\s+(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b", I);
    private static final Pattern ONGOING = Pattern.compile(
            "^(?:ongoing|at all times|always|continuous(?:ly)?|on an ongoing basis|on a continuous basis|throughout|24\\s*x\\s*7|real[- ]time|permanent(?:ly)?)\\b", I);
    private static final Pattern ONGOING_IN_PROSE = Pattern.compile("\\b(?:at all times|on an ongoing basis|on a continuous basis|continuously)\\b", I);
    private static final Pattern EVENT_WORD = Pattern.compile(
            "^(?:at|on|upon|before|after|each|every|when|whenever|while|with|prior to|soon after|immediately|same day|promptly"
                    + "|without delay|as soon as|as needed|as required|if|in case|once|until|till|following|during|for each|per|by|within)\\b", I);
    private static final Pattern TIME_SPAN = Pattern.compile("\\b" + NUMBER + "\\s+(?:calendar\\s+|working\\s+|business\\s+)?(?:days?|weeks?|months?|years?|hours?|minutes?)\\b", I);
    private static final Pattern SEPARATOR = Pattern.compile("^\\s*[,;:\u2013-]+\\s*");
    private static final Pattern LEADING_FILLER = Pattern.compile("^(?:at least|at the least|minimum|once)\\s+", I);

    /** Frequencies, each with the phrases that say it. In due text every phrase counts. */
    private record Frequency(DueFrequency value, Pattern anywhere, Pattern inProse) {}

    private static final List<Frequency> FREQUENCIES = List.of(
            frequency(DueFrequency.DAILY, "daily|every day|each day|every working day|each working day", "daily|every day|each day|every working day"),
            frequency(DueFrequency.WEEKLY, "weekly|every week|each week", "weekly|every week|each week"),
            frequency(DueFrequency.FORTNIGHTLY, "fortnightly|every fortnight|each fortnight", "fortnightly|every fortnight|each fortnight"),
            frequency(DueFrequency.MONTHLY, "monthly|every month|each month|every calendar month|each calendar month",
                    "every month|each month|at least monthly|on a monthly basis"),
            frequency(DueFrequency.QUARTERLY, "quarterly|every quarter|each quarter|every three months|after each quarter",
                    "quarterly|every quarter|each quarter|every three months"),
            frequency(DueFrequency.HALF_YEARLY, "half[- ]?yearly|every six months|every half[- ]?year|each half[- ]?year|six[- ]monthly|once in six months",
                    "half[- ]?yearly|every six months|every half[- ]?year|once in six months|at least once in every six months"),
            frequency(DueFrequency.ANNUAL, "annual(?:ly)?|yearly|every year|each year|every financial year|each financial year|once a year|once in a year|per annum",
                    "annually|yearly|every year|each year|every financial year|each financial year|once a year|once in a year"));

    private static final Map<String, Integer> NUMBER_WORDS = Map.ofEntries(
            Map.entry("a", 1), Map.entry("an", 1), Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3),
            Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7), Map.entry("eight", 8),
            Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11), Map.entry("twelve", 12), Map.entry("fifteen", 15),
            Map.entry("twenty", 20), Map.entry("thirty", 30), Map.entry("forty-five", 45), Map.entry("sixty", 60), Map.entry("ninety", 90));

    /** Rules for the due text, in order. */
    private static final List<Function<Context, DueRule>> DUE_TEXT_RULES = List.of(
            DueRuleParser::deadline, DueRuleParser::startDate, DueRuleParser::within, DueRuleParser::frequency,
            DueRuleParser::ongoing, DueRuleParser::eventWords, DueRuleParser::timeSpan);

    /** Rules safe on a title or a plain explanation, where words like "monthly" can describe a thing, not a timing. */
    private static final List<Function<Context, DueRule>> PROSE_RULES = List.of(
            DueRuleParser::deadline, DueRuleParser::within, DueRuleParser::proseFrequency, DueRuleParser::proseOngoing);

    private record Context(String text, String title) {}

    /** Reads the due rule. {@code dueText} is kept as it was; {@code para} gives the first cited paragraph. */
    public static DueRule parse(String dueText, String title, String plain, String para) {
        String text = clean(dueText);
        DueRule rule = text == null ? null : first(DUE_TEXT_RULES, new Context(text, title));
        if (rule == null || rule.undatedKind()) {
            DueRule prose = Optional.ofNullable(first(PROSE_RULES, new Context(clean(title), title)))
                    .orElseGet(() -> first(PROSE_RULES, new Context(clean(plain), title)));
            if (prose != null) rule = prose;
        }
        if (rule == null) rule = DueRule.undated();
        String reference = Optional.ofNullable(referenceDate(text)).or(() -> Optional.ofNullable(referenceDate(title)))
                .orElseGet(() -> referenceDate(plain));
        return rule.withSource(trim(text, 300), firstPara(para), trim(reference, 60));
    }

    /**
     * True when the due wording alone gives a rule (anything but undated), without help from the title or plain line:
     * the "due rule read" check. Blank wording is nothing to read, so true.
     */
    public static boolean readsDueText(String dueText) {
        String text = clean(dueText);
        if (text == null || text.isBlank()) return true;
        DueRule rule = first(DUE_TEXT_RULES, new Context(text, null));
        return rule != null && !rule.undatedKind();
    }

    /** A fixed deadline someone set: the rule for an obligation with a due date and no wording. */
    public static DueRule fixed(LocalDate on, String dueText, String para) {
        return DueRule.fixed(on).withSource(trim(clean(dueText), 300), firstPara(para), null);
    }

    /** The due wording held in a "Due: ..." step, as earlier versions stored it, and the other steps. */
    public record DueStep(String dueText, List<String> otherSteps) {}

    public static DueStep takeDueStep(List<String> steps) {
        String due = null;
        List<String> rest = new ArrayList<>();
        for (String s : Optional.ofNullable(steps).orElse(List.of())) {
            if (due == null && s != null && s.startsWith(DUE_STEP)) due = clean(s.substring(DUE_STEP.length()));
            else rest.add(s);
        }
        return new DueStep(due, rest);
    }

    public static String firstPara(String para) {
        if (para == null || para.isBlank()) return null;
        return trim(para.split(",")[0].strip(), 60);
    }

    private static DueRule first(List<Function<Context, DueRule>> rules, Context c) {
        if (c.text() == null) return null;
        for (Function<Context, DueRule> r : rules) {
            DueRule rule = r.apply(c);
            if (rule != null) return rule;
        }
        return null;
    }

    private static DueRule deadline(Context c) {
        Optional<RbiDates.Found> found = RbiDates.find(c.text());
        if (found.isEmpty()) return null;
        String before = c.text().substring(0, found.get().start());
        return DEADLINE_WORD.matcher(before).find() ? DueRule.fixed(found.get().date()) : null;
    }

    private static DueRule startDate(Context c) {
        Optional<RbiDates.Found> found = RbiDates.find(c.text());
        if (found.isEmpty()) return null;
        boolean bare = found.get().start() == 0 || STARTS_FROM.matcher(c.text()).find();
        if (!bare) return null;
        LocalDate from = found.get().date();
        return c.title() != null && RULES_TAKE_EFFECT.matcher(c.title().strip()).find() ? DueRule.takesEffect(from) : DueRule.ongoing(from);
    }

    private static DueRule within(Context c) {
        Matcher m = WITHIN.matcher(c.text());
        if (!m.find()) return null;
        String unit = m.group(3).toLowerCase(Locale.ROOT);
        boolean calendar = m.group(2) == null || m.group(2).strip().equalsIgnoreCase("calendar");
        Integer n = number(m.group(1));
        String after = m.group(4) == null ? null : m.group(4).strip().replaceAll("[.;]+$", "");
        Integer days = null;
        if (unit.equals("fortnight")) days = 14;
        else if (n != null && calendar && unit.startsWith("day")) days = n;
        else if (n != null && calendar && unit.startsWith("week")) days = n * 7;
        DueFrequency every = leadingFrequency(c.text());
        if (every != null) return DueRule.recurringWithin(every, days, trim(c.text().substring(m.start()), 200));
        return days != null ? DueRule.event(days, trim(after, 200)) : DueRule.event(null, trim(c.text(), 200));
    }

    /** The frequency a wording opens with, as in "Quarterly, within 15 days of quarter end", or null. */
    private static DueFrequency leadingFrequency(String text) {
        String t = LEADING_FILLER.matcher(text).replaceFirst("");
        for (Frequency f : FREQUENCIES) {
            Matcher m = f.anywhere().matcher(t);
            if (m.find() && m.start() == 0) return f.value();
        }
        return null;
    }

    private static DueRule frequency(Context c) {
        if (EVERY_WEEKDAY.matcher(c.text()).find()) return DueRule.recurring(DueFrequency.WEEKLY, trim(c.text(), 200));
        Frequency best = null;
        int at = Integer.MAX_VALUE;
        for (Frequency f : FREQUENCIES) {
            Matcher m = f.anywhere().matcher(c.text());
            if (m.find() && m.start() < at) { best = f; at = m.start(); }
        }
        if (best != null) return DueRule.recurring(best.value(), eventBeside(c.text(), best.anywhere()));
        if (EVERY_N_YEARS.matcher(c.text()).find()) return DueRule.recurring(null, trim(c.text(), 200));
        return null;
    }

    private static DueRule proseFrequency(Context c) {
        for (Frequency f : FREQUENCIES) if (f.inProse().matcher(c.text()).find()) return DueRule.recurring(f.value(), null);
        return null;
    }

    private static DueRule ongoing(Context c) {
        return ONGOING.matcher(c.text()).find() ? DueRule.ongoing(null) : null;
    }

    private static DueRule proseOngoing(Context c) {
        return ONGOING_IN_PROSE.matcher(c.text()).find() ? DueRule.ongoing(null) : null;
    }

    private static DueRule eventWords(Context c) {
        return EVENT_WORD.matcher(c.text()).find() ? DueRule.event(null, trim(c.text(), 200)) : null;
    }

    private static DueRule timeSpan(Context c) {
        return TIME_SPAN.matcher(c.text()).find() ? DueRule.event(null, trim(c.text(), 200)) : null;
    }

    /**
     * What goes with a frequency: nothing for "Quarterly" or "At least annually", "by the 10th" for "Monthly, by the 10th",
     * and the whole text when the frequency is only part of it ("By the 5th of each month").
     */
    private static String eventBeside(String text, Pattern phrase) {
        String t = LEADING_FILLER.matcher(text).replaceFirst("");
        Matcher m = phrase.matcher(t);
        if (!m.find() || m.start() != 0) return trim(text, 200);
        String after = t.substring(m.end());
        if (after.isBlank()) return null;
        Matcher sep = SEPARATOR.matcher(after);
        if (!sep.find()) return trim(text, 200);
        String rest = after.substring(sep.end()).strip();
        return rest.isEmpty() ? null : trim(rest, 200);
    }

    private static String referenceDate(String text) {
        if (text == null) return null;
        Matcher m = REFERENCE_DATE.matcher(text);
        return m.find() ? m.group(1).strip() : null;
    }

    private static Integer number(String s) {
        if (s == null) return null;
        String n = s.toLowerCase(Locale.ROOT);
        return n.chars().allMatch(Character::isDigit) ? Integer.valueOf(n) : NUMBER_WORDS.get(n);
    }

    private static Frequency frequency(DueFrequency f, String anywhere, String inProse) {
        return new Frequency(f, Pattern.compile("\\b(?:" + anywhere + ")\\b", I), Pattern.compile("\\b(?:" + inProse + ")\\b", I));
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").strip();
        return t.isEmpty() ? null : t;
    }

    private static String trim(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(40)
    public static final class Description extends PartDescription {
        public Description() {
            super("due-rule-parser", "When a duty is due",
                    "The morning trust check and Simplify with AI for every duty, and the due rule an editor sets for an RBI return.",
                    List.of(
                            "The due wording is read first, rule by rule, and the first rule that fits wins.",
                            "\"By\", \"before\", \"not later than\" or \"on or before\" and a date: a fixed deadline.",
                            "A date at the start, or after \"from\" or \"with effect from\": in force from that date. When the duty's title starts \"Apply the\" or \"Follow the\", it is only the day the rules take effect.",
                            "\"Within 14 days of ...\", \"within a fortnight\", \"within two weeks\": due that many days after the event. \"Quarterly, within 15 days of quarter end\" is a recurring duty with that window.",
                            "Daily, weekly, fortnightly, monthly, quarterly, half-yearly or annual wording, \"every Monday\", or \"every 3 years\": a recurring duty.",
                            "\"Ongoing\", \"at all times\", \"continuously\": always in force.",
                            "Wording about an event (\"upon\", \"before\", \"when\", \"as soon as\", \"each time\"), or a time span alone: due on an event, with no day count.",
                            "When the due wording gives no date, the duty's title and then its plain explanation are read, with only the deadline, \"within\", frequency and \"at all times\" rules, because words like \"monthly\" can describe a thing there.",
                            "\"As on March 31\" is kept as the reference date."),
                    List.of(
                            "\"Within\" counts only calendar days, weeks and fortnights. Working days, business days, months, years and hours are kept as words, with no day count.",
                            "Only the first date in the wording is read.",
                            "Dates must be written like \"1 Jan 2027\", \"April 1, 2027\" or \"2026-07-01\".",
                            "Anything it can't read stays undated, never \"ongoing\"."));
        }
    }
}
