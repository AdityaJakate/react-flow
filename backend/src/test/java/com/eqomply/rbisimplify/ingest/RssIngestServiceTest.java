package com.eqomply.rbisimplify.ingest;

import com.eqomply.rbisimplify.seed.IngestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RssIngestServiceTest {

    private static final String FEED = """
            <?xml version="1.0" encoding="utf-8"?>
            <rss version="2.0"><channel><title>RBI Notifications</title>
              <item><title> Master Direction amendment </title><link>https://rbi.org.in/Scripts/NotificationUser.aspx?Id=1</link>
                <pubDate>Sat, 12 Dec 2026 18:30:00 GMT</pubDate></item>
              <item><title>Already seen</title><link>https://rbi.org.in/Scripts/NotificationUser.aspx?Id=2</link></item>
              <item><title>No zone date</title><link>https://rbi.org.in/Scripts/NotificationUser.aspx?Id=3</link>
                <pubDate>Tue, 1 Dec 2026 10:00:00</pubDate></item>
            </channel></rss>""";

    @SuppressWarnings("unchecked")
    private RssIngestService service(InboxItemRepository inbox, FeedSource feed) {
        FeedSourceRepository feeds = mock(FeedSourceRepository.class);
        when(feeds.findById(1L)).thenReturn(Optional.of(feed));
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<Object>) inv.getArgument(0)).doInTransaction(null));
        return new RssIngestService(feeds, inbox, new IngestProperties(), tx);
    }

    @Test
    void storesNewItemsAndSkipsKnownOnes() throws Exception {
        InboxItemRepository inbox = mock(InboxItemRepository.class);
        when(inbox.existsByGuid(anyString())).thenReturn(false);
        when(inbox.existsByGuid("https://rbi.org.in/Scripts/NotificationUser.aspx?Id=2")).thenReturn(true);
        List<InboxItem> saved = new ArrayList<>();
        when(inbox.save(any())).thenAnswer(inv -> { saved.add(inv.getArgument(0)); return inv.getArgument(0); });
        FeedSource feed = new FeedSource();

        int added = service(inbox, feed).parseAndStore(1L, FEED.getBytes(StandardCharsets.UTF_8));

        assertThat(added).isEqualTo(2);
        assertThat(saved.get(0).title).isEqualTo("Master Direction amendment");
        assertThat(saved.get(0).publishedAt).isEqualTo(Instant.parse("2026-12-12T18:30:00Z"));
        assertThat(saved.get(1).publishedAt).isEqualTo(Instant.parse("2026-12-01T04:30:00Z"));
        assertThat(feed.lastRunAt).isNotNull();
    }

    @Test
    void readsDateForms() {
        assertThat(RssIngestService.parseDate("Fri, 12 Dec 2026 18:30:00 GMT")).isEqualTo(Instant.parse("2026-12-12T18:30:00Z"));
        assertThat(RssIngestService.parseDate("12 Dec 2026 10:00:00 +0530")).isEqualTo(Instant.parse("2026-12-12T04:30:00Z"));
        assertThat(RssIngestService.parseDate("not a date")).isNull();
    }

    @Test
    void refusesDoctypes() {
        String evil = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><rss><channel><item><title>&e;</title></item></channel></rss>";
        InboxItemRepository inbox = mock(InboxItemRepository.class);
        assertThatThrownBy(() -> service(inbox, new FeedSource()).parseAndStore(1L, evil.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(Exception.class);
        verify(inbox, never()).save(any());
    }
}
