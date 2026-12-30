package com.eqomply.rbisimplify.carveout;

import com.eqomply.rbisimplify.entitytype.EntityClassAliases;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: every sentence here was written for these tests in RBI's style; none is RBI's text. */
class CarveOutRulesTest {
    static final Map<String, String> TYPES = Map.of("NBFC", "Non-banking financial company (NBFC)", "SFB", "Small finance bank",
            "UCB", "Urban co-operative bank", "SCB", "Commercial bank");
    static final EntityClassAliases ALIASES = new EntityClassAliases(List.of(
            new EntityClassAliases.Alias("NBFC-D", "NBFC", List.of("Middle Layer", "Upper Layer"), null, List.of("deposit taking NBFCs"), "Deposit taking."),
            new EntityClassAliases.Alias("NBFC-ND-SI", "NBFC", List.of(), null, List.of(), "Depends on size.")));
    static final CarveOutRules.Vocabulary V = CarveOutRules.of(TYPES, ALIASES);
    static final ObjectMapper JSON = new ObjectMapper();

    static ParagraphIndex index(String... noAndBody) {
        List<ParagraphIndex.Para> ps = new java.util.ArrayList<>();
        for (int i = 0; i < noAndBody.length; i += 2) ps.add(new ParagraphIndex.Para(noAndBody[i], "c2", "Chapter II: Reporting", noAndBody[i + 1]));
        return new ParagraphIndex(ps, null);
    }

    static CarveOutRules.Found only(ParagraphIndex index) {
        List<CarveOutRules.Found> f = CarveOutRules.find(index, V);
        assertEquals(1, f.size(), f.toString());
        return f.get(0);
    }

    @Test
    void thisParagraphShallNotApplyTo() throws Exception {
        CarveOutRules.Found f = only(index("5", "NBFCs shall report frauds within 14 days. This paragraph shall not apply to Base Layer NBFCs."));
        assertEquals(CarveOutRules.Kind.EXCLUDES, f.kind());
        assertEquals(CarveOutRules.Scope.PARAGRAPH, f.scope());
        assertEquals("5", f.targets().get(0).no());
        assertEquals(List.of("Base Layer NBFCs"), f.named().names());
        assertEquals(JSON.readTree("{\"not\":{\"attr\":\"layer\",\"in\":[\"Base Layer\"]}}"), f.rule());
        assertEquals("Para 5", f.address());
        assertEquals("This paragraph shall not apply to Base Layer NBFCs.", f.sentence());
    }

    @Test
    void provisionsOfParagraphXApplyOnlyTo() throws Exception {
        ParagraphIndex i = index("5", "Banks shall publish the policy.", "6", "The provisions of paragraph 5 shall apply only to small finance banks and UCBs.");
        CarveOutRules.Found f = only(i);
        assertEquals(CarveOutRules.Kind.ONLY, f.kind());
        assertEquals("5", f.targets().get(0).no(), "it governs paragraph 5, though it is in 6");
        assertEquals("6", f.at().no());
        assertEquals(List.of("SFB", "UCB"), f.named().entityTypes());
        assertEquals(JSON.readTree("{\"attr\":\"entityType\",\"in\":[\"SFB\",\"UCB\"]}"), f.rule());
        assertEquals(List.of("Small finance bank", "Urban co-operative bank"), f.named().names());
    }

    @Test
    void onlyAtTheEndAndNothingIn() {
        assertEquals(CarveOutRules.Kind.ONLY, only(index("7", "This paragraph shall apply to Upper Layer NBFCs only.")).kind());
        CarveOutRules.Found f = only(index("5", "Report it.", "8", "Nothing in paragraph 5 shall apply to Housing Finance Companies."));
        assertEquals(CarveOutRules.Kind.EXCLUDES, f.kind());
        assertEquals(List.of("HFC"), f.named().nbfcTypes());
        assertEquals(List.of(), f.named().entityTypes(), "\"NBFCs\" beside an NBFC type is not all NBFCs");
    }

    @Test
    void notwithstandingNamesWhoMust() throws Exception {
        String body = "NBFCs shall review the policy every year. Notwithstanding anything contained in paragraph 4, Upper Layer NBFCs shall review it every quarter.";
        CarveOutRules.Found f = only(index("9", body));
        assertEquals(CarveOutRules.Kind.ONLY, f.kind());
        assertEquals(CarveOutRules.Scope.SENTENCE, f.scope());
        assertEquals(body.indexOf("Notwithstanding"), f.start());
        assertEquals(JSON.readTree("{\"attr\":\"layer\",\"in\":[\"Upper Layer\"]}"), f.rule());
    }

    @Test
    void thisClauseIsAddressedWithItsClause() {
        String body = "The NBFC shall:\n(a) appoint a CCO;\n(b) file the return monthly. This clause shall not apply to NBFC-MFIs.";
        CarveOutRules.Found f = only(index("12", body));
        assertEquals(CarveOutRules.Scope.CLAUSE, f.scope());
        assertEquals("(b)", f.clause().label());
        assertEquals("Para 12(b)", f.address());
        assertEquals(List.of("MFI"), f.named().nbfcTypes());
    }

    @Test
    void olderClassNames() throws Exception {
        CarveOutRules.Found f = only(index("3", "This paragraph shall apply only to NBFC-D."));
        assertEquals(List.of("Middle Layer", "Upper Layer"), f.named().layers());
        assertEquals(JSON.readTree("{\"attr\":\"layer\",\"in\":[\"Middle Layer\",\"Upper Layer\"]}"), f.rule());
        assertEquals(List.of(), CarveOutRules.find(index("3", "This paragraph shall apply only to NBFC-ND-SI."), V),
                "a class whose layer depends on size can't be put as a rule");
    }

    @Test
    void sentencesThatNarrowNothing() {
        assertEquals(List.of(), CarveOutRules.find(index("1", "These Directions shall not apply to Government owned NBFCs."), V), "a whole document is its own rule");
        assertEquals(List.of(), CarveOutRules.find(index("1", "This paragraph shall apply to all NBFCs."), V), "\"apply to\" alone narrows nothing");
        assertEquals(List.of(), CarveOutRules.find(index("1", "This paragraph shall not apply to the cases in Annex II."), V), "nobody we know is named");
        assertEquals(List.of(), CarveOutRules.find(index("1", "The NBFC shall report the matter to RBI within 7 days."), V));
        assertEquals(List.of(), CarveOutRules.find(index("1", "The provisions of paragraphs 5 to 7 shall not apply to UCBs."), V), "a range is not read");
    }

    @Test
    void severalNamedAreAnyOfThem() throws Exception {
        CarveOutRules.Found f = only(index("4", "This paragraph shall not apply to Upper Layer NBFCs and commercial banks."));
        assertEquals(JSON.readTree("{\"not\":{\"any\":[{\"attr\":\"entityType\",\"in\":[\"SCB\"]},{\"attr\":\"layer\",\"in\":[\"Upper Layer\"]}]}}"), f.rule());
    }

    @Test
    void theFingerprintIgnoresSpacing() {
        CarveOutRules.Found a = only(index("5", "This paragraph shall not apply to Base Layer NBFCs."));
        CarveOutRules.Found b = only(index("5", "This paragraph  shall not apply to\nBase Layer NBFCs."));
        assertEquals(a.sentenceSha(), b.sentenceSha());
    }

    @Test
    void combiningKeepsTheDutysOwnRule() throws Exception {
        var carve = JSON.readTree("{\"not\":{\"attr\":\"layer\",\"in\":[\"Base Layer\"]}}");
        var doc = JSON.readTree("{\"attr\":\"entityType\",\"in\":[\"NBFC\"]}");
        assertEquals(JSON.readTree("{\"all\":[{\"attr\":\"entityType\",\"in\":[\"NBFC\"]},{\"not\":{\"attr\":\"layer\",\"in\":[\"Base Layer\"]}}]}"),
                CarveOuts.combine(doc, carve));
        assertEquals(carve, CarveOuts.combine(null, carve));
    }

    @Test
    void lines() {
        assertEquals("Who it covers may be narrower: see para 5.1 proviso", CarveOutViews.line("Para 5.1 proviso", List.of("Upper Layer NBFCs"), "only", false));
        assertEquals("Covers only Upper Layer NBFCs, as para 5.1 says", CarveOutViews.line("Para 5.1", List.of("Upper Layer NBFCs"), "only", true));
        assertEquals("Doesn't cover Base Layer NBFCs, as Ch IV, 2 says", CarveOutViews.line("Ch IV, 2", List.of("Base Layer NBFCs"), "excludes", true));
    }
}
