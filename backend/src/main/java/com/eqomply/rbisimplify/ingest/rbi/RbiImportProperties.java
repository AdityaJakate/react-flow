package com.eqomply.rbisimplify.ingest.rbi;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Settings for reading full text and new notifications from RBI's website. See application.yml. */
@Component
@ConfigurationProperties(prefix = "app.rbi-import")
public class RbiImportProperties {
    /** Run the import on its schedule. The admin buttons work either way. */
    private boolean enabled = true;
    private String cron = "0 30 1 * * *";
    private String baseUrl = "https://www.rbi.org.in/Scripts/";
    /** Pause between two requests to RBI, so the import never loads their site. */
    private long delayMs = 3000;
    /** Most documents whose text is read in one run. */
    private int maxDocumentsPerRun = 500;
    /** Notification ids are read from here upwards the first time; later runs carry on from the highest id known. */
    private long notificationsFromId = 12600;
    /** Most notification pages tried in one run. */
    private int maxNotificationPagesPerRun = 1500;
    /** A run stops looking for new notifications after this many ids in a row that have no page. */
    private int stopAfterMisses = 40;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { enabled = v; }
    public String getCron() { return cron; }
    public void setCron(String v) { cron = v; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String v) { baseUrl = v.endsWith("/") ? v : v + "/"; }
    public long getDelayMs() { return delayMs; }
    public void setDelayMs(long v) { delayMs = v; }
    public int getMaxDocumentsPerRun() { return maxDocumentsPerRun; }
    public void setMaxDocumentsPerRun(int v) { maxDocumentsPerRun = v; }
    public long getNotificationsFromId() { return notificationsFromId; }
    public void setNotificationsFromId(long v) { notificationsFromId = v; }
    public int getMaxNotificationPagesPerRun() { return maxNotificationPagesPerRun; }
    public void setMaxNotificationPagesPerRun(int v) { maxNotificationPagesPerRun = v; }
    public int getStopAfterMisses() { return stopAfterMisses; }
    public void setStopAfterMisses(int v) { stopAfterMisses = v; }
}
