package com.eqomply.rbisimplify.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClaudeSimplifierTest {
    @Test
    void buildsAStructuredRequestWithoutCallingTheApi() {
        AiProperties p = new AiProperties();
        ClaudeSimplifier c = new ClaudeSimplifier(p);
        assertFalse(c.available(), "no key, no calls");
        var params = c.params(AiSimplifyService.SYSTEM, "Type: Circular\n<document_text>\n[Para 1]\nText\n</document_text>");
        String body = params.rawParams()._body().toString();
        assertTrue(body.contains("claude-opus-5-5"), body);
        assertTrue(body.contains("obligations"), body);
        assertTrue(body.contains("medium"), body);
        assertTrue(body.contains("quote"), "each duty may carry its exact sentence: " + body);
        assertTrue(body.contains("Each sentence cites the paragraphs it comes from"), "summary sentences carry citations: " + body);
        p.setApiKey("  sk-test  ");
        assertTrue(c.available());
    }

    @Test
    void buildsAStructuredDutyPassRequest() {
        var params = new ClaudeSimplifier(new AiProperties()).params(DutyPassRules.SYSTEM, "prompt", DutyPassResult.class);
        String body = params.rawParams()._body().toString();
        assertTrue(body.contains("dueWording"), body);
        assertTrue(body.contains("board_approval"), body);
    }
}
