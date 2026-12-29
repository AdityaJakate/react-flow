package com.eqomply.rbisimplify.golden;

/** Lets tests in other packages reach {@link GoldenScorer#clauseRight}, which is package-private. */
public final class GoldenScorerClauseProbe {
    private GoldenScorerClauseProbe() {}

    public static Boolean clauseRight(String goldClause, boolean citesParagraph, String storedClause) {
        return GoldenScorer.clauseRight(goldClause, citesParagraph, storedClause);
    }
}
