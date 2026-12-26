package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.Condition;
import com.eqomply.rbisimplify.applicability.Condition.Op;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileQuestionsTest {
    private final ProfileQuestions q = ProfileQuestions.of(Map.of("NBFC", "Non-banking financial company (NBFC)", "SCB", "Commercial bank"),
            schema());

    private static com.fasterxml.jackson.databind.JsonNode schema() {
        try {
            return new ObjectMapper().readTree("""
                    {"fields": [
                      {"key": "layer", "label": "Layer", "type": "select", "options": ["Base Layer", "Middle Layer", "Upper Layer"]},
                      {"key": "nbfcType", "label": "NBFC type", "type": "select",
                       "options": [{"value": "ICC", "label": "Investment and credit company"}, {"value": "NOFHC", "label": "NOFHC"}]},
                      {"key": "takesDeposits", "label": "Takes public deposits", "type": "yesno"},
                      {"key": "activities", "label": "What you do", "type": "multi",
                       "options": [{"value": "goldLoan", "label": "Gold loans"}, {"value": "msme", "label": "MSME loans"}]}
                    ]}""");
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static Condition c(String attr, Op op, boolean negated, String... values) {
        return new Condition(attr, op, List.of(values), negated, false);
    }

    @Test
    void questionsUseTheSetupLabels() {
        assertThat(q.question("entityType")).isEqualTo("Entity type");
        assertThat(q.question("activities")).isEqualTo("What you do");
        assertThat(q.question("unknownAttr")).isEqualTo("unknownAttr");
    }

    @Test
    void answersUseOptionLabels() {
        assertThat(q.answer("entityType", "NBFC")).isEqualTo("Non-banking financial company (NBFC)");
        assertThat(q.answer("activities", List.of("goldLoan", "msme"))).isEqualTo("Gold loans, MSME loans");
        assertThat(q.answer("activities", List.of())).isNull();
        assertThat(q.answer("takesDeposits", "no")).isEqualTo("No");
        assertThat(q.answer("takesDeposits", true)).isEqualTo("Yes");
        assertThat(q.answer("layer", null)).isNull();
        assertThat(q.answer("nbfcType", "Other")).isEqualTo("Other");
    }

    @Test
    void ruleNeedsInPlainWords() {
        assertThat(q.ruleNeeds(c("entityType", Op.IS, false, "NBFC"))).isEqualTo("Non-banking financial company (NBFC)");
        assertThat(q.ruleNeeds(c("entityType", Op.IN, false))).isEqualTo("No entity type is listed for this document yet");
        assertThat(q.ruleNeeds(c("layer", Op.IN, false, "Middle Layer", "Upper Layer"))).isEqualTo("One of: Middle Layer, Upper Layer");
        assertThat(q.ruleNeeds(c("layer", Op.IN, false, "Upper Layer"))).isEqualTo("Upper Layer");
        assertThat(q.ruleNeeds(c("nbfcType", Op.NOT_IN, false, "NOFHC"))).isEqualTo("Not: NOFHC");
        assertThat(q.ruleNeeds(c("activities", Op.HAS, false, "goldLoan"))).isEqualTo("Includes: Gold loans");
        assertThat(q.ruleNeeds(c("activities", Op.HAS, true, "goldLoan"))).isEqualTo("Does not include: Gold loans");
        assertThat(q.ruleNeeds(c("layer", Op.IS, true, "Base Layer"))).isEqualTo("Not: Base Layer");
        assertThat(q.ruleNeeds(c("takesDeposits", Op.IS, false, "yes"))).isEqualTo("Yes");
    }
}
