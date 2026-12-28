package com.eqomply.rbisimplify.golden;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Every hand-check file in the build loads and keeps the format; a broken one is refused by name. */
class GoldenSetTest {
    @Test
    void everyHandCheckFileLoads() {
        List<GoldenFile> files = new GoldenSet().files();
        assertTrue(files.size() >= 12, "the 12 hand-checked documents: " + files.size());
        for (GoldenFile f : files) {
            assertFalse(f.duties().isEmpty(), f.document() + " lists duties");
            assertTrue(GoldenScorer.saysAi(f.labelledBy()), f.document() + " says it was labelled by AI: " + f.labelledBy());
            for (GoldenFile.GoldDuty d : f.duties()) {
                assertNotNull(GoldenText.goldAddress(d.chapter(), d.para(), d.clause()), f.document() + " " + d.id() + " has a paragraph number: " + d.para());
            }
        }
        assertTrue(files.stream().noneMatch(f -> f.document().equals("baseline")), "baseline.json is not a hand-check file");
    }

    @Test
    void aBrokenFileIsRefusedWithItsNameAndWhy() {
        String json = """
                {"document": "md-1", "labelledBy": "AI", "duties": [{"id": "g1", "para": "5", "sentence": ""}, {"id": "g1", "para": "", "sentence": "x"}]}""";
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> GoldenSet.read("md-2.json", new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))));
        assertTrue(e.getMessage().contains("md-2.json"), e.getMessage());
        assertTrue(e.getMessage().contains("is named md-2.json"), e.getMessage());
        assertTrue(e.getMessage().contains("g1 has no sentence"), e.getMessage());
        assertTrue(e.getMessage().contains("g1 is used twice"), e.getMessage());
        assertTrue(e.getMessage().contains("has no paragraph"), e.getMessage());
        assertThrows(IllegalStateException.class, () -> GoldenSet.read("x.json", new ByteArrayInputStream("{".getBytes(StandardCharsets.UTF_8))));
    }
}
