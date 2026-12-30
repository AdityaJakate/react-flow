package com.eqomply.rbisimplify.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/** Settings for AI simplification. Nothing is sent anywhere until an API key is set. See application.yml. */
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    /**
     * A provider with an OpenAI-style chat API. Claude is not one of these: it keeps its own settings above.
     * outputLimitField is the request field that caps the answer's length, which differs between providers.
     */
    public record Provider(String name, String apiKey, String baseUrl, String model, String outputLimitField) {
        public Provider {
            name = clean(name); apiKey = clean(apiKey); baseUrl = clean(baseUrl); model = clean(model);
            outputLimitField = clean(outputLimitField).isEmpty() ? "max_tokens" : clean(outputLimitField);
        }

        /** Key, address and model are all filled in. */
        public boolean ready() { return !apiKey.isEmpty() && !baseUrl.isEmpty() && !model.isEmpty(); }

        private static String clean(String v) { return v == null ? "" : v.trim(); }
    }

    /** Run on its schedule when an API key is set. The admin button works either way. */
    private boolean enabled = true;
    /** Claude's key. The settings from here to effort apply to Claude only. */
    private String apiKey = "";
    /** Leave empty for Anthropic's API. Set only to go through a proxy or gateway. */
    private String baseUrl = "";
    private String model = "claude-opus-5-5";
    /** low, medium, high, xhigh or max. Higher reads more carefully and costs more. */
    private String effort = "medium";
    private String cron = "0 30 3 * * *";
    /** Most documents simplified in one run, to keep each night's cost predictable. */
    private int maxDocumentsPerRun = 100;
    /** Most documents the due and duty type pass sends in one run (AI_DUTY_PASS_MAX_DOCS). */
    private int dutyPassMaxDocuments = 50;
    /** Documents whose text is longer than this many characters are skipped and marked "Too long". */
    private int maxInputChars = 1_200_000;
    private long maxOutputTokens = 16000;
    /**
     * Most AI tokens (in and out, every AI run on record) in one calendar month, India time. 0 means no limit. When the
     * month's runs reach it, the simplify job stops before sending the next document.
     */
    private long monthlyTokenBudget = 0;
    /** How many duties one run of the AI checker asks about at most; the next run carries on. */
    private int checkMaxDuties = 200;
    /** A document with more than one chapter, or longer than this many characters, is read one chapter per call ({@link ChapterReading}). */
    private int chunkChars = ChapterReading.DEFAULT_CHUNK_CHARS;
    /** Empty means the first provider with a key, Claude first. Otherwise claude or a name from the list below. */
    private String provider = "";
    /** Every provider other than Claude, in the order they are tried. */
    private List<Provider> providers = List.of();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { enabled = v; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String v) { apiKey = v == null ? "" : v.trim(); }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String v) { baseUrl = v == null ? "" : v.trim(); }
    public String getModel() { return model; }
    public void setModel(String v) { model = v; }
    public String getEffort() { return effort; }
    public void setEffort(String v) { effort = v; }
    public String getCron() { return cron; }
    public void setCron(String v) { cron = v; }
    public int getMaxDocumentsPerRun() { return maxDocumentsPerRun; }
    public void setMaxDocumentsPerRun(int v) { maxDocumentsPerRun = v; }
    public int getDutyPassMaxDocuments() { return dutyPassMaxDocuments; }
    public void setDutyPassMaxDocuments(int v) { dutyPassMaxDocuments = v; }
    public int getMaxInputChars() { return maxInputChars; }
    public void setMaxInputChars(int v) { maxInputChars = v; }
    public long getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(long v) { maxOutputTokens = v; }
    public int getChunkChars() { return chunkChars; }
    public void setChunkChars(int v) { chunkChars = Math.max(1000, v); }
    public int getCheckMaxDuties() { return checkMaxDuties; }
    public void setCheckMaxDuties(int v) { checkMaxDuties = Math.max(1, v); }
    public long getMonthlyTokenBudget() { return monthlyTokenBudget; }
    public void setMonthlyTokenBudget(long v) { monthlyTokenBudget = Math.max(0, v); }
    public String getProvider() { return provider; }
    public void setProvider(String v) { provider = v == null ? "" : v; }
    public List<Provider> getProviders() { return providers; }
    public void setProviders(List<Provider> v) { providers = v == null ? List.of() : List.copyOf(v); }
}
