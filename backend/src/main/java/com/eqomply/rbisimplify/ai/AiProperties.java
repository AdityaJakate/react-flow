package com.eqomply.rbisimplify.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Settings for AI simplification. Nothing is sent anywhere until an API key is set. See application.yml. */
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    /** Run on its schedule when an API key is set. The admin button works either way. */
    private boolean enabled = true;
    private String apiKey = "";
    /** Leave empty for Anthropic's API. Set only to go through a proxy or gateway. */
    private String baseUrl = "";
    private String model = "claude-opus-5-5";
    /** low, medium, high, xhigh or max. Higher reads more carefully and costs more. */
    private String effort = "medium";
    private String cron = "0 30 3 * * *";
    /** Most documents simplified in one run, to keep each night's cost predictable. */
    private int maxDocumentsPerRun = 100;
    /** Documents whose text is longer than this many characters are skipped and marked "Too long". */
    private int maxInputChars = 1_200_000;
    private long maxOutputTokens = 16000;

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
    public int getMaxInputChars() { return maxInputChars; }
    public void setMaxInputChars(int v) { maxInputChars = v; }
    public long getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(long v) { maxOutputTokens = v; }
}
