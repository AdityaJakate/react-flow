package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who RBI's sentence makes do a duty: the regulated entity, RBI itself, the customer, the auditor or another body. Read
 * from the head of the sentence's subject: the words before its first duty word ("shall", "should", "must", "may", "is
 * required to", "will"), after the last comma before it, up to a phrase about something else ("with the borrower"). A
 * passive sentence ("shall be notified") is the entity's unless it names who acts ("by the auditor"). Anything the rules
 * don't name is the entity's. Pure.
 */
public final class BearerRules {
    private BearerRules() {}

    public static final String ENTITY = "entity", RBI = "rbi", CUSTOMER = "customer", AUDITOR = "auditor", OTHER_BODY = "other_body";
    public static final List<String> ALL = List.of(ENTITY, RBI, CUSTOMER, AUDITOR, OTHER_BODY);

    /** The first word that makes the sentence say what someone does. */
    static final Pattern VERB = Pattern.compile("\\b(shall|should|must|may|will|is required to|are required to|is advised to|are advised to"
            + "|is expected to|are expected to)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern RBI_SUBJECT = Pattern.compile("\\b(reserve bank|rbi|the bank \\(rbi\\))\\b", Pattern.CASE_INSENSITIVE);
    /** An internal auditor or the internal audit is the entity's own function. */
    private static final Pattern INTERNAL = Pattern.compile("\\binternal\\s+audit", Pattern.CASE_INSENSITIVE);
    private static final Pattern AUDITOR_SUBJECT = Pattern.compile("\\b(auditors?|audit firms?|chartered accountants?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CUSTOMER_SUBJECT = Pattern.compile("\\b(customers?|borrowers?|depositors?|account holders?|applicants?|cardholders?"
            + "|card holders?|investors?|guarantors?|complainants?|beneficiar(y|ies)|subscribers?|policyholders?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern OTHER_SUBJECT = Pattern.compile("\\b(government|sebi|irdai|pfrda|nabard|national housing bank|nhb|fiu-ind"
            + "|financial intelligence unit|ombudsman|credit information compan(y|ies)|cersai|indian banks'? association|iba|dicgc"
            + "|deposit insurance and credit guarantee corporation|npci|clearing corporation|tribunal|court|central registry)\\b", Pattern.CASE_INSENSITIVE);
    /** Entity words that, when also in the subject, make it the entity's even if another body is named there too. */
    private static final Pattern ENTITY_SUBJECT = Pattern.compile("\\b(banks?|nbfcs?|res?|regulated entit(y|ies)|compan(y|ies)|board|institutions?"
            + "|lenders?|ucbs?|sfbs?|arcs?|aifis?|hfcs?|cics?|payment aggregators?)\\b", Pattern.CASE_INSENSITIVE);

    /** "shall be notified": the subject is acted on, so it is not who must act. "Required", "liable" and the like are not. */
    private static final Pattern PASSIVE = Pattern.compile("^\\s*(?:not\\s+)?be\\s+(?:[a-z]+ly\\s+)?(?!required|expected|obliged|entitled|liable|responsible|able|eligible)"
            + "([a-z]+(?:ed|en|wn|ne|nt|lt|pt|id|ld|ung|un))\\b", Pattern.CASE_INSENSITIVE);
    /** Who a passive sentence names as acting: "shall be reported by the auditor". */
    private static final Pattern AGENT = Pattern.compile("^\\s*(?:not\\s+)?be\\s+(?:[a-z]+ly\\s+)?[a-z]+\\s+by\\s+(?:the\\s+)?([^,;.]{2,60})", Pattern.CASE_INSENSITIVE);
    /** Where the subject's own words end and a phrase about something else begins: "The agreement with the borrower". */
    private static final Pattern HEAD_END = Pattern.compile("\\s(?:with|by|of|to|for|from|in|on|under|received|issued|made|given|between|among"
            + "|through|against|at|whose|which|who|that|containing|relating|regarding|about)\\s", Pattern.CASE_INSENSITIVE);

    /** The bearer of {@code sentence}: who its subject names, else {@link #ENTITY}. */
    public static String of(String sentence) {
        String subject = subject(sentence);
        if (subject == null) return ENTITY;
        Matcher verb = mainVerb(sentence);
        if (verb != null && PASSIVE.matcher(sentence.substring(verb.end())).find()) {
            // Acted on: who acts is named after "by", if at all; otherwise it is the entity's to do.
            Matcher agent = AGENT.matcher(sentence.substring(verb.end()));
            return agent.find() ? named(head(agent.group(1))) : ENTITY;
        }
        return named(head(subject));
    }

    /** The subject's own words: up to the first phrase about something else ("The loan agreement" of "The loan agreement with the borrower"). */
    static String head(String subject) {
        Matcher m = HEAD_END.matcher(" " + subject + " ");
        return m.find() ? (" " + subject + " ").substring(0, m.start()).strip() : subject;
    }

    /**
     * Who the subject's head names. The name must end the head: "The Customer Acceptance Policy" is a policy, not a
     * customer, and "RBI inspection reports" are reports.
     */
    private static String named(String subject) {
        String h = subject.replaceAll("[\\s\\p{Punct}’]+$", "").replaceAll("(?i)'s$|’s$", "");
        if (endsWith(RBI_SUBJECT, h) && !entityOnly(h.replaceAll("(?i)reserve bank", " "))) return RBI;
        if (INTERNAL.matcher(h).find()) return ENTITY;
        if (endsWith(AUDITOR_SUBJECT, h)) return AUDITOR;
        boolean entity = entityOnly(h);
        if (endsWith(CUSTOMER_SUBJECT, h) && !entity) return CUSTOMER;
        // "Credit information companies": the body's own name is not the entity's word "companies".
        if (endsWith(OTHER_SUBJECT, h) && !entityOnly(OTHER_SUBJECT.matcher(h).replaceAll(" "))) return OTHER_BODY;
        return ENTITY;
    }

    private static boolean endsWith(Pattern name, String head) {
        Matcher m = name.matcher(head);
        int end = -1;
        while (m.find()) end = m.end();
        return end >= 0 && head.substring(end).replaceAll("(?i)\\b(of india|itself|concerned|alone)\\b", "").isBlank();
    }

    /**
     * The bearer a duty gets: the rules' reading of its exact sentence when that names someone other than the entity,
     * else the AI's answer when it is a known value, else the entity.
     */
    public static String decide(String sentence, String aiAnswer) {
        String rules = of(sentence);
        if (!ENTITY.equals(rules)) return rules;
        String ai = known(aiAnswer);
        return ai == null ? ENTITY : ai;
    }

    /** The value in its stored spelling, or null when it isn't one of {@link #ALL}. */
    public static String known(String value) {
        if (value == null) return null;
        String v = value.strip().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (v.equals("other") || v.equals("otherbody")) v = OTHER_BODY;
        return ALL.contains(v) ? v : null;
    }

    /** Words for each bearer, as admin lists show them. */
    public static String label(String bearer) {
        return switch (bearer == null ? ENTITY : bearer) {
            case RBI -> "RBI";
            case CUSTOMER -> "The customer";
            case AUDITOR -> "The auditor";
            case OTHER_BODY -> "Another body";
            default -> "The entity";
        };
    }

    /** A clause that only sets the scene ("In cases where customers are required to ..."), not the sentence's own subject. */
    private static final Pattern SUBORDINATE = Pattern.compile("^\\s*(?:\\(?[a-z0-9ivx]{1,4}\\)\\s*)?(?:in\\s+cases?\\s+where|in\\s+case|where|wherever"
            + "|if|when|whenever|unless|while|although|though|since|as long as)\\b", Pattern.CASE_INSENSITIVE);

    /**
     * The words before the sentence's main duty word, after the last comma, ";" or ":" before it, with any opening list
     * marker or "Provided that" taken off; null when the sentence has no duty word. A duty word inside an opening
     * "Where ..." or "In cases where ..." clause is passed over for the next one.
     */
    static String subject(String sentence) {
        Matcher m = mainVerb(sentence);
        if (m == null) return null;
        String before = sentence.substring(0, m.start());
        int cut = Math.max(Math.max(before.lastIndexOf(','), before.lastIndexOf(';')), before.lastIndexOf(':'));
        String s = cut >= 0 ? before.substring(cut + 1) : before;
        s = s.replaceFirst("^\\s*\\(?[a-z0-9ivx]{1,4}\\)\\s*", "").replaceFirst("(?i)^\\s*provided(\\s+further)?\\s+that\\s+", "");
        // "... that the bank shall": the subject is after the last "that".
        Matcher that = Pattern.compile("(?i)\\b(that|where|if|when|unless)\\b").matcher(s);
        int last = -1;
        while (that.find()) last = that.end();
        if (last >= 0 && last < s.length()) s = s.substring(last);
        return s.strip();
    }

    /** The first duty word whose clause is not an opening "Where ..." clause, else the first; null when there is none. */
    static Matcher mainVerb(String sentence) {
        if (sentence == null) return null;
        Matcher m = VERB.matcher(sentence);
        int first = -1;
        while (m.find()) {
            if (first < 0) first = m.start();
            String before = sentence.substring(0, m.start());
            int cut = Math.max(Math.max(before.lastIndexOf(','), before.lastIndexOf(';')), before.lastIndexOf(':'));
            if (!SUBORDINATE.matcher(cut >= 0 ? before.substring(cut + 1) : before).find()) return verbAt(sentence, m.start());
        }
        return first < 0 ? null : verbAt(sentence, first);
    }

    private static Matcher verbAt(String sentence, int from) {
        Matcher f = VERB.matcher(sentence);
        f.find(from);
        return f;
    }

    private static boolean entityOnly(String subject) {
        return ENTITY_SUBJECT.matcher(subject).find();
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(41)
    public static final class Description extends PartDescription {
        public Description() {
            super("bearer-rules", "Who must do it",
                    "Simplify with AI, when it stores each duty; the duty-sentence scan; and the backfill of duty dates and bearers.",
                    List.of(
                            "The subject of RBI's sentence decides: the words before its first \"shall\", \"should\", \"must\", \"may\", \"will\", \"is required to\" or \"is advised to\", after the last comma before it, and only up to a phrase about something else, so \"The loan agreement with the borrower shall\" is about the agreement.",
                            "A passive sentence (\"The customer shall be notified\", \"RBI shall be informed\") is the entity's to do, unless it names who acts (\"shall be certified by the auditor\").",
                            "\"The Reserve Bank shall\" or \"RBI may\" is RBI's own duty or power. \"The auditor shall\" is the auditor's; an internal auditor or the internal audit is the entity's own.",
                            "\"The customer\", \"the borrower\", \"the depositor\", \"the applicant\" and the like are the customer's, unless the subject names the bank or NBFC too.",
                            "The government, SEBI, NABARD, the Ombudsman, a credit information company and similar bodies are another body's.",
                            "Everything else is the entity's. When the rules find the entity, the AI's own answer may name someone else.",
                            "Duties that are not the entity's leave the register: they are kept, shown to editors under \"Not the entity's duty\", never count as missed duties, and an editor can change the bearer back.",
                            "A duty an editor checked stays in the register whatever the rules or the AI read later; only an editor changes who must do it. An editor's change waits for a second editor, and the duty stays in the register, labelled, until that check passes."),
                    List.of(
                            "Only the subject is read. A sentence such as \"The bank shall ensure that the borrower signs\" is the bank's, even though the borrower acts.",
                            "A subject the rules don't know, such as a committee outside the entity named in other words, is read as the entity's.",
                            "Duties stored before bearers were read count as the entity's until the backfill job reads them."));
        }
    }
}
