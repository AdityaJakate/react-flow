package com.eqomply.rbisimplify.penalty;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The kind of entity RBI penalised, read from its name by keywords. Our mapping, not RBI's words: RBI's press release
 * names the entity, not its type. Each group lists the entity types it covers, so a reader's own type picks one.
 * The order of {@link #of} matters: "Small Finance Bank" is a bank, "Housing Finance" is not an NBFC group here,
 * a co-operative or rural bank is not a commercial bank. Pure.
 */
public enum EntityGroup {
    BANK("Banks", "banks", List.of("SCB", "SFB", "PB", "LAB")),
    COOP_BANK("Co-operative banks", "co-operative banks", List.of("UCB", "RCB")),
    RRB("Regional rural banks", "regional rural banks", List.of("RRB")),
    NBFC("NBFCs", "NBFCs", List.of("NBFC")),
    HFC("Housing finance companies", "housing finance companies", List.of("NBFC")),
    PSO("Payment system operators", "payment system operators", List.of("PA")),
    OTHER("Not sure from the name", "entities we could not place from the name", List.of());

    private final String label;
    private final String inSentence;
    private final List<String> entityTypes;

    EntityGroup(String label, String inSentence, List<String> entityTypes) {
        this.label = label; this.inSentence = inSentence; this.entityTypes = entityTypes;
    }

    public String label() { return label; }

    /** The label inside a sentence: "8 penalties loaded for co-operative banks". */
    public String inSentence() { return inSentence; }

    public List<String> entityTypes() { return entityTypes; }

    private static final int I = Pattern.CASE_INSENSITIVE;
    private static final Pattern BANK_WORD = Pattern.compile("\\bbank\\b", I);
    private static final Pattern CO_OPERATIVE = Pattern.compile("\\bco-?\\s?operative\\b|\\bsahakari\\b", I);
    private static final Pattern RURAL = Pattern.compile("\\bgramin\\b|\\bgrameen\\b|\\bregional rural\\b", I);
    private static final Pattern HOUSING_FINANCE = Pattern.compile("\\bhousing finance\\b", I);
    private static final Pattern PAYMENTS = Pattern.compile("\\bpayments?\\b|\\bwallets?\\b|\\bremit", I);
    private static final Pattern NBFC_WORDS = Pattern.compile(
            "\\bfinance\\b|\\bfinancial\\b|\\bfincorp\\b|\\bfinserv\\b|\\bfinvest\\b|\\bcapital\\b|\\bcredit\\b|\\bleasing\\b"
                    + "|\\binvestments?\\b|\\bnbfc\\b|\\bloans?\\b|\\bfinlease\\b", I);

    /** The group a penalised entity's name points to; OTHER when no keyword fits. */
    public static EntityGroup of(String entityName) {
        if (entityName == null || entityName.isBlank()) return OTHER;
        String n = entityName.toLowerCase(Locale.ROOT);
        boolean bank = BANK_WORD.matcher(n).find();
        boolean coOperative = CO_OPERATIVE.matcher(n).find();
        if (coOperative) return bank ? COOP_BANK : OTHER; // a co-operative society that is not a bank is not ours to place
        if (bank && RURAL.matcher(n).find()) return RRB;
        if (bank) return BANK;
        if (HOUSING_FINANCE.matcher(n).find()) return HFC;
        if (PAYMENTS.matcher(n).find()) return PSO;
        if (NBFC_WORDS.matcher(n).find()) return NBFC;
        return OTHER;
    }

    /** By name, as the API spells it. @throws IllegalArgumentException for an unknown name (a 400) */
    public static EntityGroup parse(String name) {
        for (EntityGroup g : values()) if (g.name().equals(name)) return g;
        throw new IllegalArgumentException("entityGroup must be one of: "
                + String.join(", ", java.util.Arrays.stream(values()).map(Enum::name).toList()) + ".");
    }
}
