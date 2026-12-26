# AI Provider Choice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Whoever runs the site can put in a key for Claude, ChatGPT, Gemini, DeepSeek, Qwen or another model, and the AI summaries use it.

**Architecture:** The app already has a `Simplifier` interface with one implementation, for Claude. Claude keeps it. One new class covers every other provider, because they all accept the same OpenAI-style request. At startup, one small configuration class picks the provider from the keys that are set.

**Tech Stack:** Java 21, Spring Boot 3.4.1 (`RestClient`, already included), React 18, TypeScript. No new dependencies.

**Spec:** the next section of this file. Written against commit `32a83f0` of `AdityaJakate/react-flow`.

## Spec

1. Supported: Claude, ChatGPT (OpenAI), Gemini, DeepSeek, Qwen, and any other service with an OpenAI-style API, such as Kimi, GLM or a model you host yourself.
2. The provider whose key is set is used. Nothing else needs changing.
3. If several keys are set, the first in this order is used: Claude, OpenAI, Gemini, DeepSeek, Qwen, custom. `AI_PROVIDER` overrides the order.
4. With no key, the AI step is off and the site works as it does now.
5. Every provider gets the same prompt and the same checks. An obligation or penalty that cites a paragraph not in the document is dropped, as today.
6. The admin area shows which provider and model are in use.
7. Keys are set on the server in `deploy/.env`. They never appear in the website, the API's replies or the logs.

**Not included**
- Visitors typing in their own key. Summaries are written once and stored for everyone, so a visitor's key would add no benefit and would make the site responsible for other people's keys.
- Switching to a second provider when the first one fails. Failed documents are already retried the next night.
- Rewriting documents that already have a summary.

## Global Constraints

- No new libraries. Keep the Anthropic SDK for Claude.
- Existing installs must keep working with no change to `.env`: `ANTHROPIC_API_KEY`, `ANTHROPIC_BASE_URL`, `AI_MODEL` and `AI_EFFORT` keep their meaning and apply to Claude only.
- Never log a key, or put one in an error message, a status reply or the database.
- A wrong AI setting must never stop the public site from starting.
- Do not change the prompt's rules or the citation checks in `AiSimplifyService.store`.
- If simple code does the job, use it. Comments say why, not what.
- Work on branch `feature/ai-providers`.

**Roles, if run with subagents:** Java developer: Tasks 1 and 2. React developer: Task 3. Each task is reviewed by a fresh reviewer for that language.

## Review Focus

1. An existing `.env` holds `AI_MODEL=claude-opus-5-5` and the owner adds only an OpenAI key: OpenAI must not be sent a Claude model name. *(Task 2)*
2. `AI_PROVIDER=gemini` is set but the Gemini key is missing: the AI step is off and says why. It does not quietly use another provider. *(Task 2)*
3. The model returns broken or cut-off JSON: the document is marked Failed, and nothing half-read is saved. *(Task 1)*
4. The provider rejects the key: the error is clear and does not contain the key. *(Task 1)*
5. A custom model name is longer than the 60-character database column: the result is still saved. *(Task 2)*

## Provider settings

| Provider | Key | Address | Default model | Model setting | Output limit field |
|---|---|---|---|---|---|
| `claude` | `ANTHROPIC_API_KEY` | set by the SDK | `claude-opus-5-5` | `AI_MODEL` | set by the SDK |
| `openai` | `OPENAI_API_KEY` | `https://api.openai.com/v1` | `gpt-6.3-astra` | `OPENAI_MODEL` | `max_completion_tokens` |
| `gemini` | `GEMINI_API_KEY` | `https://generativelanguage.googleapis.com/v1beta/openai` | `gemini-3.8-flash` | `GEMINI_MODEL` | `max_tokens` |
| `deepseek` | `DEEPSEEK_API_KEY` | `https://api.deepseek.com` | `deepseek-flash` | `DEEPSEEK_MODEL` | `max_tokens` |
| `qwen` | `QWEN_API_KEY` | `https://dashscope-intl.aliyuncs.com/compatible-mode/v1` | `qwen3.8-max` | `QWEN_MODEL` | `max_tokens` |
| `custom` | `CUSTOM_AI_API_KEY` | `CUSTOM_AI_BASE_URL` | none | `CUSTOM_AI_MODEL` | `max_tokens` |

Names and addresses were taken from the providers' own documentation on 26 December 2026. Models change often, so check them again on the day you build this.

Qwen keys work only in their own region. The address above is for Singapore; `QWEN_BASE_URL` changes it. Alibaba now recommends an address that contains your workspace ID, though the older one still works.

## File Structure

| File in `backend/src/main/java/com/eqomply/rbisimplify/ai/` | Responsibility |
|---|---|
| `OpenAiStyleSimplifier.java` | New. Sends one document to any OpenAI-style API and reads the answer |
| `AiConfig.java` | New. Picks the provider from the settings |
| `Simplifier.java` | Changed. Also reports its provider and model |
| `ClaudeSimplifier.java` | Changed. No longer registers itself; `AiConfig` creates it |
| `AiProperties.java` | Changed. Holds the list of other providers |
| `AiSimplifyService.java` | Changed. Reports the active provider and model |

---

### Task 1: One client for every OpenAI-style provider

**Files:**
- Create: `OpenAiStyleSimplifier.java`, `docs/decisions/0004-one-client-for-other-ai-providers.md`
- Modify: `AiProperties.java`, `Simplifier.java`, `ClaudeSimplifier.java`
- Test: `backend/src/test/java/com/eqomply/rbisimplify/ai/OpenAiStyleSimplifierTest.java`

**Interfaces:**
- Produces:

```java
// In AiProperties, with a getter and setter for the list
record Provider(String name, String apiKey, String baseUrl, String model, String outputLimitField) {
    boolean ready();   // key, address and model are all filled in
}
private List<Provider> providers = List.of();

// In Simplifier
String provider();   // "claude", "openai", ...
String model();

OpenAiStyleSimplifier(AiProperties.Provider provider, long maxOutputTokens, RestClient.Builder http)
```

- [ ] **Step 1: Write the failing tests** with `MockRestServiceServer.bindTo(builder)`, so no real API is called

```java
@Test void sendsOneJsonRequest() {
    // POST {baseUrl}/chat/completions, header "Authorization: Bearer test-key"
    // $.model = "deepseek-flash", $.response_format.type = "json_object", $.max_tokens = 16000
    // $.messages[0].role = "system", and its content contains "JSON" and "whatChanged"
    // $.messages[1].role = "user", with the document text unchanged
}
@Test void usesTheProvidersOutputLimitField() { /* openai */ jsonPath("$.max_completion_tokens").value(16000); }
@Test void readsTheAnswer() {
    assertEquals("Done", a.outcome()); assertEquals(1, a.result().obligations().size());
    assertEquals(120, a.inputTokens()); assertEquals(45, a.outputTokens());   // usage.prompt_tokens, usage.completion_tokens
}
@Test void cutOffAnswerFails()   { /* finish_reason "length" */ assertEquals("Failed: the answer was longer than the output limit", a.outcome()); }
@Test void brokenJsonFails()     { assertEquals("Failed: the answer was not valid JSON", a.outcome()); assertNull(a.result()); }
@Test void emptyAnswerFails()    { assertEquals("Failed: no answer came back", a.outcome()); }
@Test void refusalIsDeclined()   { /* message.refusal is set, or finish_reason "content_filter" */ assertEquals("Declined", a.outcome()); }
@Test void rejectedKeyIsClear()  { /* 401 */ assertEquals("Failed: openai rejected the API key", a.outcome()); }
@Test void otherErrorsHideTheKey() { /* 400 with a body repeating the key */ assertEquals("Failed: openai answered with error 400", a.outcome()); }
@Test void triesAgainWhenBusy()  { /* 429, 503, then 200 */ assertEquals("Done", a.outcome()); server.verify(); }
```

- [ ] **Step 2: Run and see them fail**

Run: `cd backend && mvn test -Dtest=OpenAiStyleSimplifierTest`
Expected: compile error, `OpenAiStyleSimplifier` missing.

- [ ] **Step 3: Implement it**

- Use `json_object` for every provider. It is the one JSON setting they all support, and `AiSimplifyService.store` already checks every citation.
- `json_object` does not fix the field names, so add this to the end of the system message. DeepSeek and Qwen also require the word "JSON" in the prompt:

```
Reply with one JSON object and nothing else, in exactly this shape:
{"summary": ["..."], "whatChanged": "...",
 "obligations": [{"title": "...", "plain": "...", "paragraphs": ["12"], "due": "...", "priority": "High"}],
 "penalties": [{"text": "...", "paragraphs": ["12"]}]}
summary: 3 to 6 short sentences in plain English. whatChanged: what an amendment, notification or circular changes, or "".
obligations: at most 25, most important first; title of at most 12 words; due as the text states it, or "";
priority is High (a deadline or stated penalty), Medium (an ongoing duty) or Low (record keeping).
Use [] when there are none.
```

- Read the answer with Jackson into the existing `AiResult`, ignoring unknown fields.
- Try up to 3 times on 429 and 5xx, waiting 2 then 10 seconds. Take the waiting time as a package-private setting so tests don't wait.

- [ ] **Step 4: Update Claude to match**

`ClaudeSimplifier.provider()` returns `"claude"` and `model()` returns `props.getModel()`. Leave the rest as it is.

- [ ] **Step 5: Run all backend tests**

Run: `mvn test`. Expected: BUILD SUCCESS.

- [ ] **Step 6: Write decision 0004**

Options: each provider's own Java library, a framework such as Spring AI, or one small client. One small client: every provider here accepts the same request, so one class replaces five libraries. Claude keeps its own library because it already works, guarantees the answer's shape, and has a fallback model. Cost: the other providers can return the wrong shape, which marks a document Failed. Revisit if one provider fails often.

- [ ] **Step 7: Commit**

```bash
git add backend docs
git commit -m "Add one AI client for OpenAI-style providers"
```

---

### Task 2: Pick the provider from the keys

**Files:**
- Create: `AiConfig.java`
- Modify: `ClaudeSimplifier.java` (remove `@Component`), `AiProperties.java`, `AiSimplifyService.java`, `backend/src/main/resources/application.yml`, `deploy/docker-compose.yml`, `deploy/.env.example`, `README.md`, `docs/EXTENDING.md`
- Test: `backend/src/test/java/com/eqomply/rbisimplify/ai/AiConfigTest.java`, `AiSimplifyServiceTest.java`

**Interfaces:**
- Consumes: `OpenAiStyleSimplifier` and `Provider` from Task 1.
- Produces: `@Bean Simplifier simplifier(AiProperties props)`; new setting `app.ai.provider`; `provider` and `problem` fields in the reply of `GET /api/admin/ai/simplify`.

- [ ] **Step 1: Write the failing tests**

`props(...)` is a test helper that fills in the settings table above with the given keys.

```java
@Test void usesTheOnlyKeySet()      { assertEquals("gemini", pick(props("gemini")).provider()); }
@Test void claudeComesFirst()       { assertEquals("claude", pick(props("openai", "claude")).provider()); }
@Test void followsTheOrder()        { assertEquals("openai", pick(props("qwen", "openai", "deepseek")).provider()); }
@Test void theOwnerCanChoose()      { /* provider = "qwen" */ assertEquals("qwen", pick(props("claude", "qwen")).provider()); }
@Test void aClaudeModelNameNeverGoesToOpenAi() {
    // AI_MODEL is "claude-opus-5-5" and only the OpenAI key is set
    assertEquals("gpt-6.3-astra", pick(props("openai")).model());
}
@Test void chosenProviderWithoutAKeyIsOff() { /* provider = "gemini", only Claude's key set */
    assertFalse(pick(p).available()); assertEquals("gemini", pick(p).provider());
}
@Test void unknownProviderIsOff()   { /* provider = "chatgtp" */ assertFalse(pick(p).available()); }
@Test void noKeysMeansOff()         { assertFalse(pick(props()).available()); }
@Test void customNeedsAddressAndModel() { /* key only */ assertFalse(pick(p).available()); }
```

In `AiSimplifyServiceTest`: `store` with a model name of 80 characters leaves `d.aiModel` at 60 or fewer.

- [ ] **Step 2: Run and see them fail**

Run: `mvn test -Dtest='AiConfigTest,AiSimplifyServiceTest'`. Expected: compile error, `AiConfig` missing.

- [ ] **Step 3: Implement `AiConfig`**

Compare `AI_PROVIDER` without regard to capitals or spaces. When the choice can't be used, return a `Simplifier` that is not available, and log one warning naming the missing setting, never its value. Build the `RestClient` with a 10-second connect timeout and a 10-minute read timeout, the same as Claude's.

- [ ] **Step 4: Add the settings**

In `application.yml`, add `provider: ${AI_PROVIDER:}` and a `providers` list in the order of the table. Adding another provider later is five lines here and no Java:

```yaml
    providers:
      - name: openai
        api-key: ${OPENAI_API_KEY:}
        base-url: ${OPENAI_BASE_URL:https://api.openai.com/v1}
        model: ${OPENAI_MODEL:gpt-6.3-astra}
        output-limit-field: max_completion_tokens
```

Pass every new variable through `docker-compose.yml`, using `:-` with the default from the table. In `.env.example`, add the keys with this comment above them: "Set one key. The matching AI is used."

- [ ] **Step 5: Report what is in use**

`AiSimplifyService.status()` takes `provider` and `model` from the simplifier. When the AI step is off, `problem` says why in one sentence: "No API key is set.", "AI_PROVIDER is gemini, but GEMINI_API_KEY is empty." or "AI_PROVIDER is chatgtp, which isn't a known provider." In `run`, use `simplifier.model()` instead of `props.getModel()`. In `store`, shorten the model name to 60 characters.

- [ ] **Step 6: Update the documents**

README: the Settings table, "AI summaries, obligations and penalties", and the cost paragraph, so they no longer say only Claude is used. `EXTENDING.md`: how to add a provider.

- [ ] **Step 7: Run everything, then try a real key**

Run: `mvn test`. Expected: BUILD SUCCESS.
Set one non-Claude key and `AI_MAX_DOCS=3` in `deploy/.env`, run `./deploy.sh`, and press "Simplify now" in the admin area. Expected: up to 3 documents Done. Open each one and compare every obligation with the paragraph quoted beside it. Repeat for each provider you plan to use. If no document is waiting, this can't be tested until RBI issues a new one.

- [ ] **Step 8: Commit**

```bash
git add backend deploy docs README.md
git commit -m "Use whichever AI provider has a key"
```

---

### Task 3: Show the provider in the admin area

**Files:**
- Modify: `frontend/src/api/admin.ts`, `frontend/src/pages/admin/AdminInboxPage.tsx`
- Test: `frontend/src/pages/admin/AiCard.test.tsx` (export `AiCard` from `AdminInboxPage.tsx`)

**Interfaces:**
- Consumes: `provider: string` and `problem?: string` from Task 2, added to the `AiStatus` type.

- [ ] **Step 1: Write the failing tests**

```tsx
// provider "gemini", model "gemini-3.8-flash", keySet true
expect(await screen.findByText(/Each night Gemini \(gemini-3\.8-flash\) reads documents/)).toBeInTheDocument();
// keySet false, problem "No API key is set."
expect(await screen.findByText(/^Off\. No API key is set\./)).toBeInTheDocument();
expect(screen.getByRole('button', { name: 'Simplify now' })).toBeDisabled();
```

- [ ] **Step 2: Run and see them fail**

Run: `cd frontend && npx vitest run src/pages/admin`. Expected: FAIL.

- [ ] **Step 3: Implement**

Names shown: Claude, ChatGPT, Gemini, DeepSeek, Qwen, and "Custom model". The "off" text becomes: "Off. {problem} Set a key for Claude, ChatGPT, Gemini, DeepSeek, Qwen or another model on the server. Each document costs API credits."

- [ ] **Step 4: Run everything and commit**

Run: `npm test && npm run build`. Expected: all pass.

```bash
git add frontend
git commit -m "Show which AI provider is in use"
```
