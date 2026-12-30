package com.eqomply.rbisimplify.golden;

import com.eqomply.rbisimplify.jobs.GoldenScoreJob;
import com.eqomply.rbisimplify.jobs.JobResult;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import com.eqomply.rbisimplify.jobs.JobRunner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The register as every migration and the seed pack leave it, scored against the hand-checked set. Prints the scores.
 * Each overall measure must stay within 3 points of src/main/resources/golden/baseline.json. To move the baseline on
 * purpose, run this test with -Dgolden.recordBaseline=true (it then writes the file from this run) and commit it.
 */
@SpringBootTest(properties = {
        "app.ingest.enabled=false", "app.rbi-import.enabled=false", "app.ai.enabled=false", "app.admin.password=test-only"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class GoldenScoreIntegrationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");

    static final Path BASELINE = Path.of("src/main/resources/golden", GoldenSet.BASELINE);
    static final double ALLOWED_DROP = 3.0;
    /** Set to true to write the baseline from this run, on purpose. */
    static final String RECORD_BASELINE = "golden.recordBaseline";

    @Autowired JobRunner jobs;
    @Autowired GoldenScoreService scores;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void theMigratedRegisterScoresNoWorseThanTheBaseline() throws Exception {
        JobResult run = jobs.runAndWait(GoldenScoreJob.ID, Trigger.MANUAL, "editor1");
        assertEquals(JobResult.Outcome.SUCCEEDED, run.outcome(), run::toString);
        JsonNode latest = scores.latest().orElseThrow();
        System.out.println(table(latest));

        assertTrue(latest.get("documents").size() >= 1, "hand-checked documents are in the migrated register");
        assertEquals(12, latest.get("goldenFiles").asInt());
        assertTrue(latest.get("labelledByAi").asBoolean());
        for (JsonNode d : latest.get("documents")) {
            assertTrue(d.has("goldDuties") && d.has("storedDuties") && d.has("complete") && d.has("fragments"), d.toString());
        }

        if (Boolean.getBoolean(RECORD_BASELINE)) {
            Files.writeString(BASELINE, baseline(latest));
            System.out.println("Wrote the baseline to " + BASELINE.toAbsolutePath());
        }
        assertTrue(Files.exists(BASELINE), "No baseline to compare with: run this test once with -D" + RECORD_BASELINE + "=true and commit "
                + BASELINE + ". A missing file must not let a drop pass unseen.");
        JsonNode base = json.readTree(Files.readString(BASELINE));
        for (var e : (Iterable<java.util.Map.Entry<String, JsonNode>>) () -> base.get("overall").fields()) {
            JsonNode was = e.getValue(), now = latest.get("overall").get(e.getKey());
            if (was == null || was.isNull()) continue;
            assertTrue(now != null && !now.isNull(), e.getKey() + " was " + was + " in the baseline and is not measured now");
            assertTrue(now.asDouble() >= was.asDouble() - ALLOWED_DROP,
                    e.getKey() + " fell to " + now.asDouble() + " from the baseline " + was.asDouble());
        }

        // The admin page's view of it.
        mvc.perform(get("/api/admin/accuracy").with(user("editor1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.latest.overall.recall").value(latest.get("overall").get("recall").isNull() ? null : latest.get("overall").get("recall").asDouble()))
                .andExpect(jsonPath("$.latest.documents[0].code").isString())
                .andExpect(jsonPath("$.latest.labelledBy[0]").value("Compliance expert agent (AI), not a person"))
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.goldenFiles").value(12))
                .andExpect(jsonPath("$.labelledByAi").value(true))
                .andExpect(jsonPath("$.gate.line").isString())
                .andExpect(jsonPath("$.metrics.ambiguousCitations").isNumber());
        mvc.perform(post("/api/admin/accuracy").with(user("editor1")).with(csrf())).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.goldenFiles").value(12));
        mvc.perform(get("/api/admin/accuracy")).andExpect(status().isUnauthorized());
    }

    /** The overall and per-document scores, as baseline.json keeps them. */
    private String baseline(JsonNode latest) throws IOException {
        ObjectNode b = json.createObjectNode();
        b.put("note", "Scores of the migrated register (every Flyway migration and the seed pack, no re-anchor run) against the "
                + "hand-checked set, from the first run of GoldenScoreIntegrationTest. The set was labelled by an AI compliance agent, "
                + "not a person. The test fails when an overall measure falls more than 3 points below this. Run the test with -Dgolden.recordBaseline=true "
                + "to record a new baseline.");
        b.put("recordedOn", LocalDate.now().toString());
        b.put("promptVersion", com.eqomply.rbisimplify.ai.AiSimplifyService.PROMPT_VERSION);
        b.set("overall", latest.get("overall"));
        b.set("overallComplete", latest.get("overallComplete"));
        ObjectNode docs = b.putObject("documents");
        for (JsonNode d : latest.get("documents")) {
            ObjectNode n = docs.putObject(d.get("code").asText());
            for (String k : new String[]{"complete", "fragments", "goldDuties", "storedDuties", "matched"}) n.set(k, d.get(k));
            n.set("scores", d.get("scores"));
        }
        b.set("documentsNotInRegister", latest.get("documentsNotInRegister"));
        return json.copy().enable(SerializationFeature.INDENT_OUTPUT).writeValueAsString(b) + "\n";
    }

    private static String table(JsonNode r) {
        StringBuilder s = new StringBuilder("\nHand-check scores (percent; - = not measured)\n");
        s.append(String.format(Locale.ROOT, "%-10s %8s %5s %5s %5s %7s %9s %8s %6s %7s %6s%n", "document", "complete", "gold", "ours", "pairs",
                "recall", "precision", "citation", "span", "meaning", "due"));
        for (JsonNode d : r.get("documents")) {
            s.append(row(d.get("code").asText(), d.get("complete").asBoolean() ? "yes" : "no", d.get("goldDuties").asInt(),
                    d.get("storedDuties").asInt(), d.get("matched").asInt(), d.get("scores")));
        }
        JsonNode c = r.get("overallCounts");
        s.append(row("overall", "", c.get("goldDuties").asInt(), c.get("storedDuties").asInt(), c.get("matched").asInt(), r.get("overall")));
        JsonNode cc = r.get("overallCompleteCounts");
        s.append(row("complete", "", cc.get("goldDuties").asInt(), cc.get("storedDuties").asInt(), cc.get("matched").asInt(), r.get("overallComplete")));
        return s.toString();
    }

    private static String row(String code, String complete, int gold, int ours, int pairs, JsonNode sc) {
        return String.format(Locale.ROOT, "%-10s %8s %5d %5d %5d %7s %9s %8s %6s %7s %6s%n", code, complete, gold, ours, pairs,
                p(sc, "recall"), p(sc, "precision"), p(sc, "citationAccuracy"), p(sc, "spanExact"), p(sc, "meaningKept"), p(sc, "dueAgreement"));
    }

    private static String p(JsonNode scores, String key) {
        JsonNode v = scores.get(key);
        return v == null || v.isNull() ? "-" : String.valueOf(v.asDouble());
    }
}
