package com.eqomply.rbisimplify.returns;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads RBI's "Reporting Entity required to submit the return" wording into this app's entity types. Pure. This is
 * our reading of RBI's words and is shown as such, always beside RBI's own wording.
 *
 * <ul>
 *   <li>A named kind adds its type: "UCBs", "Small Finance Banks", "NBFC-ML", "AIFIs".</li>
 *   <li>A group adds several: "SCBs" are commercial, small finance, payments and regional rural banks; "Commercial
 *       Banks" and "CBs" add local area banks; "AD Category-I Banks" and a bare "Banks" (only when no kind of bank is
 *       named) are every kind of bank.</li>
 *   <li>"(excluding …)", "[except …]", "other than …" take named kinds away from the groups, never from kinds the
 *       wording names itself: "Commercial Banks (other than Small Finance Banks) … Small Finance Banks" keeps them.</li>
 *   <li>Wording that names no regulated entity (companies, LLPs, depositories) gives no type.</li>
 * </ul>
 */
public final class ReturnFilers {
    public enum Type { NBFC, SCB, SFB, PB, UCB, RRB, ARC, AIFI, PA, LAB, RCB, CRIC }

    private static final Set<Type> BANKS = EnumSet.of(Type.SCB, Type.SFB, Type.PB, Type.LAB, Type.RRB, Type.UCB, Type.RCB);

    /** @param excludes whether the words, inside an exclusion, take the type away (a subset such as "Foreign Banks" does not) */
    private record Term(Pattern pattern, Set<Type> types, boolean group, boolean excludes) {
        static Term kind(String regex, Type type) { return new Term(compile(regex), EnumSet.of(type), false, true); }
        static Term subset(String regex, Type type) { return new Term(compile(regex), EnumSet.of(type), false, false); }
        static Term group(String regex, Set<Type> types) { return new Term(compile(regex), EnumSet.copyOf(types), true, false); }
        private static Pattern compile(String regex) { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE); }
    }

    /** Short forms are matched case-sensitively, with (?-i:…), so "PBs" is a payments bank and "pbs" is not. */
    private static final List<Term> TERMS = List.of(
            Term.kind("\\bNBFCs?\\b|non-banking financial compan|(?-i:\\bHFCs?\\b)|peer[- ]to[- ]peer|(?-i:\\bP2Ps?\\b)"
                    + "|primary dealers?|(?-i:\\bSPDs?\\b)", Type.NBFC),
            Term.kind("(?-i:\\bARCs?\\b)|asset reconstruction", Type.ARC),
            Term.kind("(?-i:\\bAIFIs?\\b)|all india financial institution|(?-i:\\b(SIDBI|NABARD|NHB|EXIM BANK|NABFID)\\b)", Type.AIFI),
            Term.kind("payment aggregator", Type.PA),
            Term.kind("credit information compan", Type.CRIC),
            Term.kind("(?-i:\\bUCBs?\\b)|urban\\)? co-?operative bank|primary \\(urban\\)", Type.UCB),
            Term.kind("(?-i:\\b(StCBs?|DCCBs?|CCBs)\\b)|(state|central|rural) co-?operative bank", Type.RCB),
            Term.kind("(?-i:\\bRRBs?\\b)|regional rural bank", Type.RRB),
            Term.kind("(?-i:\\bSFBs?\\b)|small finance bank", Type.SFB),
            Term.kind("(?-i:\\bPBs?\\b)|payments? banks?", Type.PB),
            Term.kind("(?-i:\\bLABs?\\b)|local area bank", Type.LAB),
            Term.subset("public sector banks?|private sector banks?|foreign banks?|(?-i:\\b(PSBs|FBs)\\b)|(?-i:\\b(AXIS|HDFC|ICICI)\\b) Bank", Type.SCB),
            Term.group("(?-i:\\bSCBs?\\b)|scheduled commer(c?ial|ical) banks?", EnumSet.of(Type.SCB, Type.SFB, Type.PB, Type.RRB)),
            Term.group("(?-i:\\bCBs\\b)|(?<!scheduled )commer(c?ial|ical) banks?", EnumSet.of(Type.SCB, Type.SFB, Type.PB, Type.LAB, Type.RRB)),
            Term.group("\\b(AD|authorised dealer) category\\s*[-–]?\\s*(I|1)\\b", BANKS),
            Term.group("\\ball regulated entities\\b", EnumSet.allOf(Type.class)));
    private static final Pattern ANY_BANK = Pattern.compile("(?<!non-)\\bbanks?\\b", Pattern.CASE_INSENSITIVE);
    /** "(excluding RRBs and PBs)", "[except CICs]", or "excluding RRBs" up to the next comma, semicolon or bracket. */
    private static final Pattern EXCLUDED = Pattern.compile(
            "[(\\[]\\s*(?:excluding|except|other than)\\b[^)\\]]*[)\\]]|\\b(?:excluding|except|other than)\\b[^,;()\\[\\]]*",
            Pattern.CASE_INSENSITIVE);

    private ReturnFilers() {}

    /** The entity types RBI's filer wording covers; empty when it names none of them. */
    public static Set<Type> entityTypes(String filer) {
        Set<Type> named = EnumSet.noneOf(Type.class);
        Set<Type> grouped = EnumSet.noneOf(Type.class);
        if (filer == null || filer.isBlank()) return named;
        List<String> exclusions = new ArrayList<>();
        String kept = withoutExclusions(filer, exclusions);
        for (Term t : TERMS) {
            if (t.pattern().matcher(kept).find()) (t.group() ? grouped : named).addAll(t.types());
        }
        if (named.isEmpty() && grouped.isEmpty() && ANY_BANK.matcher(kept).find()) grouped.addAll(BANKS);
        for (String x : exclusions) {
            for (Term t : TERMS) if (t.excludes() && t.pattern().matcher(x).find()) grouped.removeAll(t.types());
        }
        named.addAll(grouped);
        return named;
    }

    private static String withoutExclusions(String filer, List<String> exclusions) {
        Matcher m = EXCLUDED.matcher(filer);
        StringBuilder kept = new StringBuilder();
        while (m.find()) {
            exclusions.add(m.group());
            m.appendReplacement(kept, " ");
        }
        m.appendTail(kept);
        return kept.toString();
    }
}
