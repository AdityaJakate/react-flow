package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the RBI returns a duty names (our mapping, never RBI's). Pure. A return is named by:
 * <ul>
 *   <li>its code with digits, however it is spaced: DNBS10, "DNBS-10", "DNBS 10", FMR-4, BSR1, MPD07;</li>
 *   <li>its letter code, such as CRILC, RAQ or LEF, its form, such as "Form VIII", or its full name, when the same
 *       text also speaks of filing (return, report, statement, submit, file, furnish…), so "issue KCC" or
 *       "the payment of dividend" alone names nothing.</li>
 * </ul>
 * Only returns filed by an entity type the duty's document covers count, when both are known: a UCB duty that says
 * "Form - I" names the UCBs' Form - I, not the co-operative banks' Form I.
 */
public final class ReturnMentions {
    public enum MatchedOn {
        CODE("code"), NAME("name");
        private final String dbValue;
        MatchedOn(String dbValue) { this.dbValue = dbValue; }
        public String dbValue() { return dbValue; }
    }

    public record ReturnRef(long id, String code, String name, Set<Type> types) {}

    public record Mention(long returnId, MatchedOn on) {}

    private static final Pattern FILING_WORDS = Pattern.compile(
            "\\b(returns?|report(s|ed|ing)?|statements?|submi(t|ts|tted|tting|ssion)|fil(e|es|ed|ing)|furnish(es|ed|ing)?|inform(s|ed)?|send|sent|certificates?)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGIT_CODE = Pattern.compile("^([A-Z]{2,})-?0*(\\d+)([A-Z]?)$");
    private static final Pattern LEADING_ACRONYM = Pattern.compile("^([A-Z]{3,}(?:-[A-Z]{2,})?|[A-Z]{2}-[A-Z]{2,})(?=\\s|$)");
    /** Acronyms at the start of a return's name that name a product or scheme, not the return: "PPI customer grievances". */
    private static final Set<String> NOT_RETURN_ACRONYMS = Set.of("RBI", "PPI", "KCC", "MTSS", "MCLR", "MSME", "FII", "DRI", "NCD", "ESOP");
    private static final Pattern BRACKETED_ACRONYM = Pattern.compile("\\(([A-Z]{3,}(?:-[A-Z0-9]+)?)\\)(?=\\s*(?:$|[-–]))");
    private static final Pattern FORM = Pattern.compile("^Form\\s*-?\\s*((?:[A-Z]{1,4}|[IVX]{1,4})(?:\\s\\d)?)\\b");
    private static final Pattern NAME_WITH_FILING_WORD = Pattern.compile(
            "\\b(return|statement|report|certificate|form|survey|statistics|proforma)\\b", Pattern.CASE_INSENSITIVE);
    /** "Fraud Monitoring Return (FMR)" is also named as "Fraud Monitoring Return". */
    private static final Pattern TRAILING_ACRONYM = Pattern.compile("\\s*\\([A-Z][A-Za-z0-9-]{1,}\\)\\s*$");
    private static final int MIN_NAME_WORDS = 3;
    private static final int MIN_NAME_LENGTH = 18;

    private record Key(long returnId, Set<Type> types, Pattern pattern, MatchedOn on, boolean needsFilingWord) {}

    private final List<Key> keys = new ArrayList<>();

    public ReturnMentions(Collection<ReturnRef> returns) {
        for (ReturnRef r : returns) keysOf(r);
    }

    /**
     * The returns named in any of these texts (title, plain words, verified quote), each once, the way it was first found.
     * @param documentTypes the entity types the duty's document covers; empty when not known
     */
    public List<Mention> in(Collection<String> texts, Set<Type> documentTypes) {
        Map<Long, MatchedOn> found = new LinkedHashMap<>();
        for (String text : texts) {
            if (text == null || text.isBlank()) continue;
            boolean filing = FILING_WORDS.matcher(text).find();
            for (Key k : keys) {
                if (found.containsKey(k.returnId()) || (k.needsFilingWord() && !filing)) continue;
                if (!documentTypes.isEmpty() && !k.types().isEmpty() && k.types().stream().noneMatch(documentTypes::contains)) continue;
                if (k.pattern().matcher(text).find()) found.put(k.returnId(), k.on());
            }
        }
        List<Mention> out = new ArrayList<>();
        found.forEach((id, on) -> out.add(new Mention(id, on)));
        return out;
    }

    private void keysOf(ReturnRef r) {
        String code = r.code();
        if (code != null) {
            Matcher d = DIGIT_CODE.matcher(code);
            if (d.matches()) add(r, digitCode(d.group(1), d.group(2), d.group(3)), MatchedOn.CODE, false);
            else if (code.replaceAll("[^A-Z]", "").length() >= 3) add(r, word(code), MatchedOn.CODE, true);
        }
        String name = r.name();
        for (Pattern p : List.of(LEADING_ACRONYM, BRACKETED_ACRONYM)) {
            Matcher m = p.matcher(name);
            while (m.find()) {
                String acronym = m.group(1);
                if (!acronym.equals(code) && !NOT_RETURN_ACRONYMS.contains(acronym)) add(r, word(acronym), MatchedOn.CODE, true);
            }
        }
        Matcher form = FORM.matcher(name);
        if (form.find()) {
            // "Form FC" is not "Form FC-GPR", another return.
            add(r, Pattern.compile("\\bForm\\s*-?\\s*" + Pattern.quote(form.group(1)) + "(?![A-Za-z0-9]|-[A-Za-z0-9])"), MatchedOn.CODE, true);
        }
        String plainName = TRAILING_ACRONYM.matcher(name).replaceFirst("");
        if (distinctive(plainName)) {
            add(r, Pattern.compile("(?<![\\w])" + flexible(plainName) + "(?![\\w])", Pattern.CASE_INSENSITIVE), MatchedOn.NAME,
                    !NAME_WITH_FILING_WORD.matcher(plainName).find());
        }
    }

    private void add(ReturnRef r, Pattern p, MatchedOn on, boolean needsFilingWord) {
        keys.add(new Key(r.id(), r.types(), p, on, needsFilingWord));
    }

    /** DNBS + 2 matches DNBS02, DNBS-02, DNBS 2 and DNBS-2, but not DNBS20 or ADNBS02. */
    private static Pattern digitCode(String letters, String number, String suffix) {
        return Pattern.compile("(?<![A-Za-z0-9])" + letters + "[-\\s]?0*" + number + suffix + "(?![A-Za-z0-9])");
    }

    /** FMR matches "FMR" and "FMR-1 form" but not "FMR-4", which is another return. */
    private static Pattern word(String acronym) {
        return Pattern.compile("(?<![A-Za-z0-9])" + Pattern.quote(acronym) + "(?![A-Za-z0-9]|-\\d)");
    }

    private static boolean distinctive(String name) {
        return name.length() >= MIN_NAME_LENGTH && name.strip().split("\\s+").length >= MIN_NAME_WORDS;
    }

    /** The name as a pattern that ignores case, runs of spaces and the kind of dash. */
    private static String flexible(String name) {
        List<String> words = new ArrayList<>();
        for (String word : name.strip().toLowerCase(Locale.ROOT).split("\\s+")) {
            List<String> pieces = new ArrayList<>();
            for (String piece : word.split("[-–—]", -1)) pieces.add(piece.isEmpty() ? "" : Pattern.quote(piece));
            words.add(String.join("[-–—]", pieces));
        }
        return String.join("\\s+", words);
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(55)
    public static final class Description extends PartDescription {
        public Description() {
            super("return-mentions", "Duties that name an RBI return",
                    "The morning returns step, which links duties to RBI's list of returns.",
                    List.of(
                            "A return is named by its code with digits, however it is spaced: DNBS10, \"DNBS-10\", \"DNBS 10\", FMR-4.",
                            "A letter code such as CRILC, a form such as \"Form VIII\", or the return's full name counts only when the same text also speaks of filing: return, report, statement, submit, file or furnish.",
                            "Only returns filed by an entity type the duty's document covers count, when both are known.",
                            "The duty's title, plain words and checked quote are read. Retired duties are not."),
                    List.of(
                            "This is our mapping, never RBI's.",
                            "A return named only by a description, without its code or name, is missed."));
        }
    }
}
