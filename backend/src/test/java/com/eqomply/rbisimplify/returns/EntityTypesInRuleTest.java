package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.returns.ReturnFilers.Type;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EntityTypesInRuleTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void readsTheEntityTypesOfARuleAtAnyDepth() throws Exception {
        assertEquals(EnumSet.of(Type.SCB), EntityTypesInRule.of(json.readTree("{\"in\": [\"SCB\"], \"attr\": \"entityType\"}")));
        assertEquals(EnumSet.of(Type.NBFC, Type.UCB), EntityTypesInRule.of(json.readTree(
                "{\"all\": [{\"in\": [\"NBFC\", \"UCB\"], \"attr\": \"entityType\"}, {\"attr\": \"layer\", \"in\": [\"ML\"]}]}")));
        assertEquals(EnumSet.of(Type.NBFC), EntityTypesInRule.of(json.readTree("{\"all\": [{\"is\": \"NBFC\", \"attr\": \"entityType\"}]}")));
        assertEquals(EnumSet.of(Type.SFB), EntityTypesInRule.of(json.readTree(
                "{\"any\": [{\"is\": \"SFB\", \"attr\": \"entityType\"}, {\"not\": {\"is\": \"PB\", \"attr\": \"entityType\"}}]}")),
                "a type under not is one the document does not cover");
    }

    @Test
    void anEmptyListUnknownCodesOrNoRuleGiveNothing() throws Exception {
        assertEquals(Set.of(), EntityTypesInRule.of(json.readTree("{\"in\": [], \"attr\": \"entityType\"}")));
        assertEquals(Set.of(), EntityTypesInRule.of(json.readTree("{\"in\": [\"XYZ\"], \"attr\": \"entityType\"}")));
        assertEquals(Set.of(), EntityTypesInRule.of(null));
    }
}
