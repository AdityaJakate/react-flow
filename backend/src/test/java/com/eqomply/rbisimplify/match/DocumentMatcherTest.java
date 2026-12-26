package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.JsonRuleEngine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentMatcherTest {
    private final JsonRuleEngine engine = new JsonRuleEngine();
    private final ObjectMapper om = new ObjectMapper();
    private final Map<String, Object> profile = Map.of("entityType", "NBFC", "layer", "Middle Layer", "activities", List.of("mfDistribution"));

    private JsonNode rule(String json) {
        try { return om.readTree(json); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private final JsonNode nbfc = rule("{\"attr\":\"entityType\",\"is\":\"NBFC\"}");
    private final JsonNode insurance = rule("{\"all\":[{\"attr\":\"entityType\",\"is\":\"NBFC\"},{\"attr\":\"activities\",\"has\":\"insuranceDistribution\"}]}");

    @Test
    void appliesWhenTheDocumentAndAllItsPartsMatch() {
        DocumentMatch m = DocumentMatcher.match(engine, profile, nbfc, List.of(), List.of(nbfc, nbfc));
        assertThat(m.kind()).isEqualTo(MatchKind.APPLIES);
        assertThat(m.conditions()).extracting(ScopedCondition::scope).containsExactly(MatchScope.DOCUMENT);
        assertThat(m.conditions().get(0).condition().met()).isTrue();
    }

    @Test
    void partlyWhenAnObligationOrChapterDoesNot() {
        DocumentMatch byObligation = DocumentMatcher.match(engine, profile, nbfc, List.of(), List.of(nbfc, insurance, insurance));
        assertThat(byObligation.kind()).isEqualTo(MatchKind.PARTLY);
        assertThat(byObligation.applies()).isTrue();
        assertThat(byObligation.conditions()).extracting(sc -> sc.scope() + ":" + sc.condition().attr() + ":" + sc.condition().met())
                .containsExactly("DOCUMENT:entityType:true", "OBLIGATION:activities:false");

        JsonNode upper = rule("{\"attr\":\"layer\",\"is\":\"Upper Layer\"}");
        DocumentMatch byChapter = DocumentMatcher.match(engine, profile, nbfc, List.of(upper), List.of());
        assertThat(byChapter.kind()).isEqualTo(MatchKind.PARTLY);
        assertThat(byChapter.conditions().get(1).scope()).isEqualTo(MatchScope.CHAPTER);
    }

    @Test
    void notMatchedListsOnlyTheDocumentsFailingConditions() {
        DocumentMatch m = DocumentMatcher.match(engine, profile, insurance, List.of(), List.of(insurance));
        assertThat(m.kind()).isEqualTo(MatchKind.NOT_MATCHED);
        assertThat(m.applies()).isFalse();
        assertThat(m.conditions()).hasSize(1);
        assertThat(m.conditions().get(0).condition().attr()).isEqualTo("activities");
        assertThat(m.conditions().get(0).scope()).isEqualTo(MatchScope.DOCUMENT);
    }

    @Test
    void aMissingRuleMatchesEveryone() {
        assertThat(DocumentMatcher.match(engine, profile, null, List.of(), List.of()).kind()).isEqualTo(MatchKind.APPLIES);
    }
}
