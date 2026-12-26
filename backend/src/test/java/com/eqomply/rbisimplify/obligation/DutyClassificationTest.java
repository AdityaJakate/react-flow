package com.eqomply.rbisimplify.obligation;

import com.eqomply.rbisimplify.ai.AiResult;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DutyClassificationTest {
    @Test
    void functionsAreKeptOnceInEnumOrder() {
        DutyClassification c = new DutyClassification(DutyType.POLICY, List.of(DutyFunction.OPS, DutyFunction.BOARD, DutyFunction.OPS));
        assertThat(c.functionValues()).containsExactly("board", "ops");
        assertThat(new DutyClassification(DutyType.POLICY, null).functions()).isEmpty();
    }

    @Test
    void parseNeedsEveryValueKnown() {
        assertThat(DutyClassification.parse("board_approval", List.of("acb", " cco"))).hasValueSatisfying(c -> {
            assertThat(c.type()).isEqualTo(DutyType.BOARD_APPROVAL);
            assertThat(c.functionValues()).containsExactly("acb", "cco");
        });
        assertThat(DutyClassification.parse("return", null)).isPresent();
        assertThat(DutyClassification.parse("Return", List.of())).isEmpty();
        assertThat(DutyClassification.parse("return", List.of("acb", "treasury"))).isEmpty();
        assertThat(DutyClassification.parse(null, List.of())).isEmpty();
    }

    @Test
    void requireSaysWhatIsWrongInPlainWords() {
        assertThatThrownBy(() -> DutyClassification.require("urgent", List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Duty type must be one of: policy, return, disclosure, board_approval, process, prohibition, records.");
        assertThatThrownBy(() -> DutyClassification.require(null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DutyClassification.require("policy", List.of("cfo")))
                .hasMessageStartingWith("Unknown function: cfo. Use one of: board, acb, rmc");
    }

    @Test
    void changesListOnlyWhatDiffers() {
        DutyClassification before = DutyClassification.require("process", List.of("ops"));
        Map<String, ObligationText.FieldChange> diff = DutyClassification.changes(before, DutyClassification.require("return", List.of("ops", "cco")));
        assertThat(diff).containsOnlyKeys("dutyType", "functions");
        assertThat(diff.get("dutyType")).isEqualTo(new ObligationText.FieldChange("process", "return"));
        assertThat(diff.get("functions")).isEqualTo(new ObligationText.FieldChange("ops", "cco, ops"));
        assertThat(DutyClassification.changes(before, DutyClassification.require("process", List.of("ops")))).isEmpty();
        assertThat(DutyClassification.changes(null, before).get("dutyType").old()).isNull();
    }

    @Test
    void theAiSchemaNamesEveryDutyTypeAndFunction() throws Exception {
        String typeText = description("dutyType"), functionText = description("functions");
        Arrays.stream(DutyType.values()).forEach(t -> assertThat(typeText).contains(t.dbValue()));
        Arrays.stream(DutyFunction.values()).forEach(f -> assertThat(functionText).contains(f.dbValue()));
    }

    private static String description(String component) throws NoSuchFieldException {
        return AiResult.Duty.class.getDeclaredField(component).getAnnotation(JsonPropertyDescription.class).value();
    }
}
