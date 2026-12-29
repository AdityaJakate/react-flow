package com.eqomply.rbisimplify.entitytype;

import com.eqomply.rbisimplify.ingest.rbi.RbiTextFacts;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** C13: older class names read as today's type, layers and NBFC type. */
class EntityClassAliasesTest {
    static final EntityClassAliases ALIASES = new EntityClassAliases(List.of(
            new EntityClassAliases.Alias("NBFC-ND-SI", "NBFC", List.of(), null,
                    List.of("systemically important non-deposit taking NBFCs"), "Depends on size."),
            new EntityClassAliases.Alias("NBFC-ND", "NBFC", List.of(), null, List.of("non-deposit taking NBFCs"), "Depends on size."),
            new EntityClassAliases.Alias("NBFC-D", "NBFC", List.of("Middle Layer", "Upper Layer"), null, List.of("deposit taking NBFCs"), "Middle Layer."),
            new EntityClassAliases.Alias("HFC", "NBFC", List.of("Middle Layer", "Upper Layer"), "HFC", List.of("housing finance companies"), "Middle Layer."),
            new EntityClassAliases.Alias("NBFC-MFI", "NBFC", List.of(), "MFI", List.of(), "Depends on size.")));

    private static List<String> names(EntityClassAliases.Found f) {
        return f.aliases().stream().map(EntityClassAliases.Alias::oldName).sorted().toList();
    }

    @Test
    void oldNamesAreFoundInTheirSpellingsLongestFirst() {
        var f = ALIASES.find("These directions apply to NBFCs-D and HFCs.");
        assertEquals(List.of("HFC", "NBFC-D"), names(f));
        assertEquals(List.of("Middle Layer", "Upper Layer"), f.layers());
        assertEquals(List.of(), f.nbfcTypes(), "NBFC-D names no type, so no type is read");
        assertEquals("NBFC", f.entityType());

        var si = ALIASES.find("applicable to systemically important non-deposit taking NBFCs");
        assertEquals(List.of("NBFC-ND-SI"), names(si), "not also NBFC-ND or NBFC-D");
        assertEquals(List.of(), si.layers(), "the layer depends on size");

        assertEquals(List.of("NBFC-ND-SI"), names(ALIASES.find("all NBFC-ND-SI")), "not NBFC-ND inside NBFC-ND-SI");
        assertEquals(List.of("NBFC-ND"), names(ALIASES.find("all non-deposit taking NBFC")), "the singular too");
        assertEquals(List.of("MFI"), ALIASES.find("NBFC-MFIs").nbfcTypes());
        assertTrue(ALIASES.find("banks and NBFCs").isEmpty());
        assertTrue(ALIASES.byName("nbfc-d").isPresent());
    }

    @Test
    void aCoverSentenceNamingNbfcsOnlyByOldClassesGetsTheirLayers() {
        RbiTextFacts.CoverTypes c = RbiTextFacts.coverTypes("These Directions shall apply to NBFC-D and HFCs.", ALIASES);
        assertEquals(Set.of("NBFC"), c.types());
        assertEquals(List.of("Middle Layer", "Upper Layer"), c.layers());
        assertTrue(c.classes().notes().contains("NBFC-D: Middle Layer."));

        RbiTextFacts.CoverTypes general = RbiTextFacts.coverTypes("These Directions shall apply to all NBFCs, including NBFC-D.", ALIASES);
        assertEquals(List.of(), general.layers(), "NBFCs in general are not narrowed");

        RbiTextFacts.CoverTypes mixed = RbiTextFacts.coverTypes("These Directions shall apply to commercial banks and NBFC-D.", ALIASES);
        assertEquals(Set.of("SCB", "NBFC"), mixed.types());
        assertEquals(List.of(), mixed.layers(), "a layer rule would leave the banks out");

        RbiTextFacts.CoverTypes si = RbiTextFacts.coverTypes("These Directions shall apply to NBFC-ND-SI.", ALIASES);
        assertEquals(Set.of("NBFC"), si.types(), "an old name alone is read as its type");
        assertEquals(List.of(), si.layers());
        assertNull(RbiTextFacts.coverTypes("These Directions shall apply to everyone.", ALIASES));
    }

    @Test
    void aRuleNamingAnOldClassIsReadAsTodays() throws Exception {
        ObjectMapper m = new ObjectMapper();
        JsonNode rule = m.readTree("{\"all\":[{\"attr\":\"entityType\",\"is\":\"NBFC-D\"},{\"attr\":\"layer\",\"in\":[\"NBFC-D\",\"Base Layer\"]},{\"attr\":\"nbfcType\",\"is\":\"NBFC-MFI\"}]}");
        JsonNode now = ALIASES.normalize(rule);
        assertEquals("NBFC", now.at("/all/0/is").asText());
        assertEquals("[\"Middle Layer\",\"Upper Layer\",\"Base Layer\"]", now.at("/all/1/in").toString());
        assertEquals("MFI", now.at("/all/2/is").asText());
        assertEquals("NBFC-D", rule.at("/all/0/is").asText(), "the stored rule is not changed");
        JsonNode plain = m.readTree("{\"attr\":\"entityType\",\"in\":[\"SCB\"]}");
        assertSame(plain, ALIASES.normalize(plain), "nothing to change");
        assertTrue(EntityClassAliases.NONE.find("NBFC-D").isEmpty());
    }
}
