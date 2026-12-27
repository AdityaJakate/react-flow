package com.eqomply.rbisimplify.ai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** No real API is called: MockRestServiceServer stands in for the provider. */
class OpenAiStyleSimplifierTest {
    static final String KEY = "test-key";
    static final String DOC = "Type: Circular\n<document_text>\n[Para 1]\nBanks shall report frauds within 14 days.\n</document_text>";
    static final String RESULT = """
            {"summary": ["Banks report frauds."], "whatChanged": "",
             "obligations": [{"title": "Report frauds within 14 days", "plain": "Tell RBI.", "paragraphs": ["1"], "due": "within 14 days", "dutyType": "return", "functions": ["cco"], "extra": 1}],
             "penalties": []}""";

    RestClient.Builder builder;
    MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    private OpenAiStyleSimplifier simplifier(String name, String field) {
        var p = new AiProperties.Provider(name, KEY, "https://api.example.com/v1/", name + "-model", field);
        var s = new OpenAiStyleSimplifier(p, 16000, builder);
        s.waits = List.of(Duration.ZERO, Duration.ZERO);
        return s;
    }

    private OpenAiStyleSimplifier deepseek() { return simplifier("deepseek", "max_tokens"); }

    private static String reply(String content, String finish) {
        String c = content == null ? "null" : com.fasterxml.jackson.databind.node.TextNode.valueOf(content).toString();
        return """
                {"choices": [{"message": {"role": "assistant", "content": %s}, "finish_reason": "%s"}],
                 "usage": {"prompt_tokens": 120, "completion_tokens": 45}}""".formatted(c, finish);
    }

    private void answers(String body) {
        server.expect(requestTo("https://api.example.com/v1/chat/completions")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    @Test
    void sendsOneJsonRequest() {
        server.expect(requestTo("https://api.example.com/v1/chat/completions"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer " + KEY))
                .andExpect(jsonPath("$.model").value("deepseek-model"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.max_tokens").value(16000))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content", containsString("JSON")))
                .andExpect(jsonPath("$.messages[0].content", containsString("whatChanged")))
                .andExpect(jsonPath("$.messages[0].content", containsString("You simplify Reserve Bank of India documents")))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value(DOC))
                .andRespond(withSuccess(reply(RESULT, "stop"), MediaType.APPLICATION_JSON));
        deepseek().simplify(AiSimplifyService.SYSTEM, DOC);
        server.verify();
    }

    @Test
    void usesTheProvidersOutputLimitField() {
        server.expect(requestTo("https://api.example.com/v1/chat/completions"))
                .andExpect(jsonPath("$.max_completion_tokens").value(16000))
                .andExpect(jsonPath("$.max_tokens").doesNotExist())
                .andRespond(withSuccess(reply(RESULT, "stop"), MediaType.APPLICATION_JSON));
        simplifier("openai", "max_completion_tokens").simplify("system", DOC);
        server.verify();
    }

    @Test
    void readsTheAnswer() {
        answers(reply(RESULT, "stop"));
        var a = deepseek().simplify("system", DOC);
        assertEquals("Done", a.outcome());
        assertEquals(1, a.result().obligations().size());
        assertEquals("Report frauds within 14 days", a.result().obligations().get(0).title());
        assertEquals("return", a.result().obligations().get(0).dutyType());
        assertEquals(List.of("cco"), a.result().obligations().get(0).functions());
        assertEquals("deepseek-model", a.model());
        assertEquals(120, a.inputTokens());
        assertEquals(45, a.outputTokens());
    }

    @Test
    void readsAnAnswerInACodeFence() {
        answers(reply("```json\n" + RESULT + "\n```", "stop"));
        assertEquals("Done", deepseek().simplify("system", DOC).outcome());
    }

    @Test
    void cutOffAnswerFails() {
        answers(reply(RESULT.substring(0, 40), "length"));
        var a = deepseek().simplify("system", DOC);
        assertEquals("Failed: the answer was longer than the output limit", a.outcome());
        assertNull(a.result());
    }

    @Test
    void brokenJsonFails() {
        answers(reply("{\"summary\": [\"half", "stop"));
        var a = deepseek().simplify("system", DOC);
        assertEquals("Failed: the answer was not valid JSON", a.outcome());
        assertNull(a.result());
    }

    @Test
    void emptyAnswerFails() {
        answers(reply(null, "stop"));
        assertEquals("Failed: no answer came back", deepseek().simplify("system", DOC).outcome());
    }

    @Test
    void refusalIsDeclined() {
        answers("""
                {"choices": [{"message": {"role": "assistant", "content": null, "refusal": "I can't help with that."}, "finish_reason": "stop"}]}""");
        assertEquals("Declined", deepseek().simplify("system", DOC).outcome());
    }

    @Test
    void contentFilterIsDeclined() {
        answers(reply("", "content_filter"));
        assertEquals("Declined", deepseek().simplify("system", DOC).outcome());
    }

    @Test
    void rejectedKeyIsClear() {
        server.expect(requestTo("https://api.example.com/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("{\"error\": \"bad key " + KEY + "\"}"));
        var a = simplifier("openai", "max_completion_tokens").simplify("system", DOC);
        assertEquals("Failed: openai rejected the API key", a.outcome());
    }

    @Test
    void otherErrorsHideTheKey() {
        server.expect(requestTo("https://api.example.com/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"error\": \"invalid request with key " + KEY + "\"}"));
        var a = simplifier("openai", "max_completion_tokens").simplify("system", DOC);
        assertEquals("Failed: openai answered with error 400", a.outcome());
        assertFalse(a.outcome().contains(KEY));
    }

    @Test
    void triesAgainWhenBusy() {
        server.expect(requestTo("https://api.example.com/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://api.example.com/v1/chat/completions")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        answers(reply(RESULT, "stop"));
        assertEquals("Done", deepseek().simplify("system", DOC).outcome());
        server.verify();
    }

    @Test
    void givesUpAfterThreeTries() {
        for (int i = 0; i < 3; i++)
            server.expect(requestTo("https://api.example.com/v1/chat/completions")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertEquals("Failed: deepseek answered with error 503", deepseek().simplify("system", DOC).outcome());
        server.verify();
    }

    @Test
    void fillsDutiesInTheirOwnShape() {
        String duties = """
                {"duties": [{"code": "ai-kyc-1", "dueWording": "within 14 days", "dutyType": "return", "functions": ["cco"], "extra": 1}]}""";
        server.expect(requestTo("https://api.example.com/v1/chat/completions"))
                .andExpect(jsonPath("$.messages[0].content", containsString("dueWording")))
                .andExpect(jsonPath("$.messages[0].content", containsString(DutyPassRules.SYSTEM.substring(0, 40))))
                .andRespond(withSuccess(reply(duties, "stop"), MediaType.APPLICATION_JSON));
        var a = deepseek().fillDuties(DutyPassRules.SYSTEM, "prompt");
        server.verify();
        assertEquals("Done", a.outcome());
        assertEquals("within 14 days", a.result().duties().get(0).dueWording());
        assertEquals(List.of("cco"), a.result().duties().get(0).functions());
        assertEquals(120, a.inputTokens());
    }

    @Test
    void aDutyAnswerThatIsNotJsonFails() {
        answers(reply("{\"duties\": [", "stop"));
        var a = deepseek().fillDuties("system", "prompt");
        assertTrue(a.isFailed());
        assertNull(a.result());
    }
}
