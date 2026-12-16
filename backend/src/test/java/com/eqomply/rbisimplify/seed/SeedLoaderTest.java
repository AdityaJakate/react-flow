package com.eqomply.rbisimplify.seed;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeedLoaderTest {
    @Test
    void readsRbiIdFromMasterDirectionLink() {
        assertEquals("12942", SeedLoader.externalId("https://www.rbi.org.in/Scripts/BS_ViewMasDirections.aspx?id=12942"));
        assertEquals("10476", SeedLoader.externalId("https://rbi.org.in/scripts/BS_ViewMasDirections.aspx?Id=10476"));
    }

    @Test
    void readsRbiIdFromNotificationLink() {
        assertEquals("13407", SeedLoader.externalId("https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13407&Mode=0"));
        assertEquals("13170", SeedLoader.externalId("https://www.rbi.org.in/Scripts/BS_CircularIndexDisplay.aspx?Id=13170"));
    }

    @Test
    void otherLinksHaveNoCatalogueId() {
        assertNull(SeedLoader.externalId("https://www.rbi.org.in/Scripts/BS_ViewMasterDirections.aspx?did=411"));
        assertNull(SeedLoader.externalId(null));
    }
}
