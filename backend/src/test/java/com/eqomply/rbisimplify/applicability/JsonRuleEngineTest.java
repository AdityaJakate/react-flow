package com.eqomply.rbisimplify.applicability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonRuleEngineTest {
    private final JsonRuleEngine engine = new JsonRuleEngine();
    private final ObjectMapper om = new ObjectMapper();

    private JsonNode rule(String json) throws Exception { return om.readTree(json); }

    private final Map<String, Object> middleIcc = Map.of(
            "entityType", "NBFC", "layer", "Middle Layer", "nbfcType", "ICC",
            "takesDeposits", "no", "activities", List.of("securitisation"));

    @Test
    void nullRuleMatchesEveryone() {
        assertThat(engine.matches(null, middleIcc)).isTrue();
    }

    @Test
    void leafOperators() throws Exception {
        assertThat(engine.matches(rule("{\"attr\":\"entityType\",\"is\":\"NBFC\"}"), middleIcc)).isTrue();
        assertThat(engine.matches(rule("{\"attr\":\"layer\",\"in\":[\"Upper Layer\",\"Top Layer\"]}"), middleIcc)).isFalse();
        assertThat(engine.matches(rule("{\"attr\":\"nbfcType\",\"notIn\":[\"NOFHC\"]}"), middleIcc)).isTrue();
        assertThat(engine.matches(rule("{\"attr\":\"activities\",\"has\":\"securitisation\"}"), middleIcc)).isTrue();
        assertThat(engine.matches(rule("{\"attr\":\"activities\",\"has\":\"projectFinance\"}"), middleIcc)).isFalse();
    }

    @Test
    void missingAttributeDoesNotMatch() throws Exception {
        assertThat(engine.matches(rule("{\"attr\":\"govtOwned\",\"is\":\"yes\"}"), middleIcc)).isFalse();
    }

    @Test
    void combinators() throws Exception {
        String deposits = "{\"any\":[{\"attr\":\"takesDeposits\",\"is\":\"yes\"},{\"attr\":\"nbfcType\",\"is\":\"HFC\"}]}";
        assertThat(engine.matches(rule(deposits), middleIcc)).isFalse();
        assertThat(engine.matches(rule(deposits), Map.of("nbfcType", "HFC"))).isTrue();
        String all = "{\"all\":[{\"attr\":\"entityType\",\"is\":\"NBFC\"},{\"not\":{\"attr\":\"layer\",\"is\":\"Base Layer\"}}]}";
        assertThat(engine.matches(rule(all), middleIcc)).isTrue();
    }

    @Test
    void booleansReadAsYesOrNo() throws Exception {
        assertThat(engine.matches(rule("{\"attr\":\"publicFunds\",\"is\":\"yes\"}"), Map.of("publicFunds", true))).isTrue();
    }

    @Test
    void validateRejectsBadRules() {
        assertThatThrownBy(() -> engine.validate(rule("{\"is\":\"NBFC\"}"))).hasMessageContaining("needs attr");
        assertThatThrownBy(() -> engine.validate(rule("{\"attr\":\"layer\"}"))).hasMessageContaining("is, in, notIn or has");
        assertThatThrownBy(() -> engine.validate(rule("{\"attr\":\"layer\",\"in\":\"Base\"}"))).hasMessageContaining("need a list");
        assertThatThrownBy(() -> engine.validate(rule("{\"all\":[]}"))).hasMessageContaining("non-empty");
    }
}
