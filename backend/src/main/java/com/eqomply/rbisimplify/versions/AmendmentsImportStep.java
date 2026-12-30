package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.ingest.rbi.RbiImportStep;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Map;

/** After each RBI import run: apply amendments and keep paragraphs and duties to today's text ({@link TextUpkeep}). */
@Component
@Order(100)
public class AmendmentsImportStep implements RbiImportStep {
    private final TextUpkeep upkeep;

    public AmendmentsImportStep(TextUpkeep upkeep) { this.upkeep = upkeep; }

    @Override public String key() { return "amendments"; }

    @Override public Map<String, Object> run() {
        try {
            Map<String, Object> r = upkeep.run(null);
            return r == null ? Map.of("skipped", "a run is already going") : r;
        } catch (RuntimeException e) {
            return Map.of("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    @Override public Map<String, Object> status() { return upkeep.last(); }
}
