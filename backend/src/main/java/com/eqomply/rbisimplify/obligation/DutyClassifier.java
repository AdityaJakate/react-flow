package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.howitworks.PartDescription;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Sorts a duty by its own words: what kind of duty it is and which functions carry it out. The one place these
 * keyword rules live; the backfill, the AI fallback and the tests all use it. This is a word match, not RBI's
 * determination, so readers see it as "sorted by our keyword rules".
 *
 * <p>Duty type: the title is read first, then the plain explanation, then RBI's verified quote; within a text the first rule
 * that matches wins, in this order: prohibition, return, disclosure, Board approval, policy, records. Nothing
 * matching anywhere means {@link DutyType#PROCESS}.
 *
 * <p>Functions: every function whose words appear in the title or the plain explanation. The quote is left out:
 * a cited paragraph often names several functions that the duty itself is not about.
 */
public final class DutyClassifier {
    private DutyClassifier() {}

    private record TypeRule(DutyType type, Predicate<String> test) {}

    private record FunctionRule(DutyFunction function, List<Pattern> patterns) {}

    private static final int CI = Pattern.CASE_INSENSITIVE;

    // ---- duty types -------------------------------------------------------------------------------------------------

    private static final List<Pattern> PROHIBITION = List.of(
            Pattern.compile("\\b(?:shall|must|should)\\s+not\\b", CI),
            // "Do not fund ...", but not "customers who do not accept" or "transactions that don't match": a description.
            Pattern.compile("(?<!\\b(?:who|that|which)\\s)\\b(?:do\\s+not|don['’]t)\\b", CI),
            Pattern.compile("\\b(?:cannot|can\\s+not|never|prohibit\\w*|forbid\\w*|bar|bars|barred)\\b", CI),
            Pattern.compile("\\bnot\\s+(?:be\\s+)?(?:allowed|permitted)\\b", CI),
            Pattern.compile("\\b(?:keep|give|take|hold|allow|charge|accept|open|pay|make|grant|offer|levy|use|sell)\\s+no\\b", CI),
            // "Avoid window dressing"; not "Keep CRR fully met to avoid penal interest", where avoiding is the purpose.
            Pattern.compile("(?<!\\bto\\s)\\bavoid\\b", CI),
            // "No oral sanctions", "No charges on dormant accounts"; not "No later than 30 days" or "No objection".
            Pattern.compile("(?:^|[.;:]\\s+)No\\s+(?!(?:later|sooner|earlier|objection|change)\\b)\\w", CI));

    /** A report to a body other than RBI that collects returns: still a return. */
    private static final Pattern REPORT_TO_OTHER_BODY = Pattern.compile(
            "\\b(?:report|submit|furnish|send|file|upload)\\w*\\b[^.;]{0,80}?\\b(?:to|with|in|on|into|through)\\s+(?:the\\s+)?"
                    + "(?:NABARD|CRILC|CICs?|credit\\s+information\\s+compan(?:y|ies)|FIU(?:-IND)?|Financial\\s+Intelligence\\s+Unit"
                    + "|NHB|National\\s+Housing\\s+Bank|CERT-In|CKYCR|Central\\s+KYC\\s+Records\\s+Registry|trade\\s+repository)\\b", CI);
    private static final Pattern PERIODIC_RETURN = Pattern.compile(
            "\\b(?:daily|weekly|fortnightly|monthly|quarterly|half[- ]yearly|annual|statutory|regulatory)\\s+returns?\\b", CI);
    private static final Pattern FILE_A_REPORT = Pattern.compile(
            "\\bfil(?:e|ed|ing)\\s+(?:\\w+\\s+){0,3}?(?:returns?|reports?|statements?|data|details|forms?)\\b", CI);
    /**
     * A duty that starts "Report ..." sends something out, unless it names an internal recipient: "Report frauds",
     * "Report your correspondents every quarter" are returns; "Report deviations to the Audit Committee" is not.
     */
    private static final Pattern REPORT_VERB = Pattern.compile("^\\s*Report\\b", CI);
    private static final Pattern INTERNAL_RECIPIENT = Pattern.compile(
            "\\bto\\s+(?:the\\s+|its\\s+|your\\s+|their\\s+)?(?:[\\w-]+\\s+){0,3}?(?:Board|committee|ACB|RMC|ALCO|management|CVO"
                    + "|customers?|borrowers?|head\\s+office|auditors?|audit|compliance|police|officer|MD|CEO)\\b", CI);

    private static final Pattern DISCLOSURE = Pattern.compile(
            "\\b(?:disclos\\w*|publish\\w*|publicis\\w*|publiciz\\w*|display\\w*|website|annual\\s+report"
                    + "|notes\\s+to\\s+(?:the\\s+)?accounts)\\b", CI);

    private static final Pattern POLICY = Pattern.compile("\\b(?:polic(?:y|ies)|frameworks?|code\\s+of\\s+conduct)\\b", CI);

    /**
     * Keeping records: a keeping verb with records, a register or a log; "record" as an instruction ("Record the
     * reasons", "and record them"); preserving anything; retaining documents or for a period. Not records that are only
     * read ("access to records", "rely on CKYCR records").
     */
    private static final List<Pattern> RECORDS = List.of(
            Pattern.compile("\\b(?:keep|keeps|maintain\\w*|preserv\\w*|retain\\w*|store|stores)\\b[^.;]{0,40}?"
                    + "\\b(?:records?|registers?|logs?|audit\\s+trails?)\\b", CI),
            Pattern.compile("(?:^|[.;:]\\s+|\\b(?:and|to|must|shall|should|always)\\s+)record\\b(?![- ]keeping)", CI),
            Pattern.compile("\\brecord[- ]keeping\\b|\\bpreserv\\w*", CI),
            Pattern.compile("\\bretain\\w*\\b[^.;]{0,40}?\\b(?:documents?|data|information|files?|copies|evidence|footage"
                    + "|for\\s+(?:at\\s+least\\s+)?(?:\\w+\\s+)?(?:years?|months?))\\b", CI));

    private static final List<TypeRule> TYPE_RULES = List.of(
            new TypeRule(DutyType.PROHIBITION, t -> anyFind(PROHIBITION, t)),
            new TypeRule(DutyType.RETURN, DutyClassifier::isReturn),
            new TypeRule(DutyType.DISCLOSURE, t -> DISCLOSURE.matcher(t).find()),
            new TypeRule(DutyType.BOARD_APPROVAL, t -> DutyPhrases.boardApproval(t).isPresent()),
            new TypeRule(DutyType.POLICY, t -> POLICY.matcher(t).find()),
            new TypeRule(DutyType.RECORDS, t -> anyFind(RECORDS, t)));

    private static boolean isReturn(String t) {
        return DutyPhrases.reportingToRbi(t).isPresent() || REPORT_TO_OTHER_BODY.matcher(t).find()
                || PERIODIC_RETURN.matcher(t).find() || FILE_A_REPORT.matcher(t).find()
                || (REPORT_VERB.matcher(t).find() && !INTERNAL_RECIPIENT.matcher(t).find());
    }

    // ---- functions --------------------------------------------------------------------------------------------------

    /** Names that contain "Board" but are a committee of the Board or another body, not the Board itself. */
    private static final Pattern NOT_THE_BOARD = Pattern.compile(
            "(?i:committees?)\\s+of\\s+(?:the\\s+|its\\s+)?Board(?:\\s+of\\s+Directors)?"
                    + "|Board[- ]level\\s+(?i:committees?)"
                    + "|(?:Exchange|Direct\\s+Taxes|Indirect\\s+Taxes(?:\\s+and\\s+Customs)?|Bankruptcy|Regulatory|Insurance|Pension)\\s+Board"
                    + "|Board\\s+(?:of|for)\\s+(?:Direct|Indirect|Financial\\s+Supervision|Regulation)\\w*");
    private static final Pattern BOARD = Pattern.compile("\\bBoards?\\b|\\bBoD\\b");

    private static final List<FunctionRule> FUNCTION_RULES = List.of(
            new FunctionRule(DutyFunction.ACB, List.of(Pattern.compile("\\baudit\\s+committee\\b", CI), Pattern.compile("\\bACB\\b"))),
            new FunctionRule(DutyFunction.RMC, List.of(Pattern.compile("\\brisk\\s+management\\s+committee\\b", CI),
                    Pattern.compile("\\bRMCB?\\b"))),
            new FunctionRule(DutyFunction.ALCO, List.of(Pattern.compile("\\bALCO\\b"), Pattern.compile("\\basset[- ]liability\\b", CI))),
            new FunctionRule(DutyFunction.ITSC_CISO, List.of(Pattern.compile("\\bIT\\s+strategy\\s+committee\\b", CI),
                    Pattern.compile("\\b(?:ITSC|CISO)\\b"), Pattern.compile("\\b(?:information|cyber)\\s*security\\b", CI))),
            new FunctionRule(DutyFunction.CCO, List.of(Pattern.compile("\\bchief\\s+compliance\\s+officer\\b", CI), Pattern.compile("\\bCCO\\b"))),
            new FunctionRule(DutyFunction.PRINCIPAL_OFFICER, List.of(Pattern.compile("\\bprincipal\\s+officers?\\b", CI))),
            new FunctionRule(DutyFunction.NODAL_OFFICER, List.of(Pattern.compile("\\bnodal\\s+officers?\\b", CI),
                    Pattern.compile("\\bgrievance\\s+redressal\\s+officers?\\b", CI))),
            new FunctionRule(DutyFunction.INTERNAL_AUDIT, List.of(Pattern.compile("\\b(?:internal|concurrent)\\s+audit\\w*", CI))),
            new FunctionRule(DutyFunction.CREDIT, List.of(Pattern.compile(
                    "\\b(?:loans?|lending|lend|lends|sanction(?:s|ed|ing)?)\\b(?!\\s+(?:list|lists|committee|regime)\\b)", CI),
                    // Credit the noun ("consumer credit", "credit to MSMEs"); not the verb ("Credit interest quarterly",
                    // "credit the amount to the account"), which is about accounts, not lending.
                    Pattern.compile("\\bcredits?\\b(?!\\s+(?:the|it|them|its|their|interest|amounts?|back|into)\\b)", CI))),
            new FunctionRule(DutyFunction.OPS, List.of(Pattern.compile("\\b(?:customers?|branch|branches|KYC|operations?|operational)\\b", CI))));

    // ---- API --------------------------------------------------------------------------------------------------------

    /** A classification and who made it. */
    public record Sorted(DutyClassification classification, ClassifiedBy by) {}

    /**
     * The duty type and functions read from the duty's words. Any text may be null. Pass the quote only once it is
     * verified as RBI's words: an unchecked quote is a whole cited paragraph, and its other clauses mislead the rules.
     */
    public static DutyClassification classify(String title, String plain, String verifiedQuote) {
        return new DutyClassification(dutyType(title, plain, verifiedQuote), functions(title, plain));
    }

    /** The AI's own sorting when its type and every function are known values; otherwise our rules. */
    public static Sorted sortAiDuty(String aiType, List<String> aiFunctions, String title, String plain, String verifiedQuote) {
        return DutyClassification.parse(aiType, aiFunctions)
                .map(c -> new Sorted(c, ClassifiedBy.AI))
                .orElseGet(() -> new Sorted(classify(title, plain, verifiedQuote), ClassifiedBy.RULES));
    }

    /** The first rule that matches the first text that any rule matches; {@link DutyType#PROCESS} when none does. */
    static DutyType dutyType(String... textsInOrder) {
        for (String text : textsInOrder) {
            if (text == null || text.isBlank()) continue;
            for (TypeRule rule : TYPE_RULES) if (rule.test().test(text)) return rule.type();
        }
        return DutyType.PROCESS;
    }

    static List<DutyFunction> functions(String... texts) {
        EnumSet<DutyFunction> found = EnumSet.noneOf(DutyFunction.class);
        for (String text : texts) {
            if (text == null || text.isBlank()) continue;
            if (BOARD.matcher(NOT_THE_BOARD.matcher(text).replaceAll(" ")).find()) found.add(DutyFunction.BOARD);
            for (FunctionRule rule : FUNCTION_RULES) if (anyFind(rule.patterns(), text)) found.add(rule.function());
        }
        return List.copyOf(found);
    }

    private static boolean anyFind(List<Pattern> patterns, String text) {
        for (Pattern p : patterns) if (p.matcher(text).find()) return true;
        return false;
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(45)
    public static final class Description extends PartDescription {
        public Description() {
            super("duty-classifier", "Duty types and who carries them out",
                    "The morning sorting step, and Simplify with AI when the AI's own sorting has unknown values.",
                    List.of(
                            "The duty type comes from the title first, then the plain explanation, then RBI's checked quote. The first type whose words match wins, in this order: prohibition, return, disclosure, Board approval, policy, records.",
                            "Prohibition: words such as \"shall not\", \"must not\", \"do not\", \"never\", \"prohibited\", \"not permitted\", \"avoid\", or a duty that starts with \"No\".",
                            "Return: reporting or submitting to RBI or to bodies that collect returns (NABARD, CRILC, credit information companies, FIU-IND, NHB, CERT-In, CKYCR), a monthly or quarterly return, filing a report, or a duty starting \"Report\" that doesn't name an internal recipient such as the Board or a committee.",
                            "Disclosure: disclose, publish, display, website, annual report or notes to accounts. Policy: policy, framework or code of conduct. Records: keeping, preserving or retaining records, registers, logs or documents.",
                            "Nothing matching means \"process\".",
                            "Who carries it out: every function named in the title or plain explanation: the Board (not a committee of the Board or another body called a Board), the audit committee, risk committee, ALCO, IT and security, chief compliance officer, principal officer, nodal officer, internal audit, credit, and operations.",
                            "An editor's sorting is never changed by these rules."),
                    List.of(
                            "It is a word match, not RBI's own sorting, so readers see it as \"sorted by our keyword rules\".",
                            "Only one type is kept: a duty that is both a return and a disclosure gets whichever comes first in the order above.",
                            "The quote is not used to find functions, because a cited paragraph often names functions the duty is not about.",
                            "An unchecked quote is never used, because it can be a whole paragraph with other duties in it."));
        }
    }
}
