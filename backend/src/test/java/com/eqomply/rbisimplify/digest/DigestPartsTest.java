package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.digest.Digest.DocumentChanges;
import com.eqomply.rbisimplify.digest.Digest.DueItem;
import com.eqomply.rbisimplify.document.Dtos.SiteChangeView;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DigestPartsTest {
    static final LocalDate TODAY = LocalDate.of(2026, 12, 28);
    static final String UNSUB = "https://rbi.example.com/api/digest/unsubscribe?token=abc";
    static final String STOP_PAGE = "https://rbi.example.com/digest/stop?token=abc";

    @Test
    void emailAddressesAreCheckedForShapeAndLength() {
        assertEquals("Asha.K@example.com", EmailAddress.normalise("  Asha.K@Example.COM "));
        for (String bad : new String[]{null, "", "asha", "asha@", "@example.com", "asha@example", "a b@example.com", "asha@@example.com",
                ".asha@example.com", "asha.@example.com", "as..ha@example.com", "asha@exa_mple.com", "asha@example.com\r\nBcc: x@y.z"})
            assertThrows(IllegalArgumentException.class, () -> EmailAddress.normalise(bad), String.valueOf(bad));
        assertThrows(IllegalArgumentException.class, () -> EmailAddress.normalise("a".repeat(65) + "@example.com"));
        String longAddress = "a@" + "b".repeat(60) + "." + ("c".repeat(60) + ".").repeat(5) + "in";
        assertTrue(longAddress.length() > 320);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EmailAddress.normalise(longAddress));
        assertEquals("An email address can be at most 320 characters.", e.getMessage());
    }

    @Test
    void tokensAreRandomUrlSafeAndComparedWhole() {
        String a = DigestTokens.generate(), b = DigestTokens.generate();
        assertNotEquals(a, b);
        assertEquals(43, a.length());
        assertTrue(DigestTokens.wellFormed(a));
        assertTrue(DigestTokens.matches(a, a));
        assertFalse(DigestTokens.matches(a, b));
        assertFalse(DigestTokens.matches(null, a));
        assertFalse(DigestTokens.wellFormed("short"));
        assertFalse(DigestTokens.wellFormed(a.substring(1) + "/"));
    }

    @Test
    void signUpsAreThrottledWithoutSayingSo() {
        ObjectMapper json = new ObjectMapper();
        ObjectNode nbfc = json.createObjectNode().put("entityType", "NBFC");
        Instant now = Instant.parse("2026-12-26T06:30:00Z");
        assertTrue(DigestSubscriptions.shouldSend(List.of(), nbfc, now));
        DigestSubscription recent = sub(DigestStatus.PENDING, nbfc, now.minusSeconds(60));
        assertFalse(DigestSubscriptions.shouldSend(List.of(recent), nbfc, now), "one confirm email per 10 minutes");
        DigestSubscription active = sub(DigestStatus.ACTIVE, nbfc, now.minusSeconds(86_400));
        assertFalse(DigestSubscriptions.shouldSend(List.of(active), nbfc, now), "already getting these answers");
        assertTrue(DigestSubscriptions.shouldSend(List.of(active), json.createObjectNode().put("entityType", "SCB"), now));
        List<DigestSubscription> waiting = List.of(sub(DigestStatus.PENDING, nbfc, now.minusSeconds(7200)),
                sub(DigestStatus.PENDING, nbfc, now.minusSeconds(7200)), sub(DigestStatus.PENDING, nbfc, now.minusSeconds(7200)));
        assertFalse(DigestSubscriptions.shouldSend(waiting, json.createObjectNode().put("entityType", "SCB"), now));
    }

    static DigestSubscription sub(DigestStatus status, ObjectNode profile, Instant created) {
        DigestSubscription s = new DigestSubscription();
        s.status = status; s.profile = profile; s.createdAt = created;
        return s;
    }

    @Test
    void changesAreGroupedByTheDocumentThatCausedThem() {
        List<SiteChangeView> feed = List.of(change("o1", "added", "kycA"), change("o2", "added", "kycA"), change("o3", "retired", "kycA"),
                change("o4", "changed", "rbc"), change("o5", "reviewed", "gov"));
        List<DocumentChanges> groups = ChangeGroups.group(feed, code -> "https://x/documents/" + code);
        assertEquals(2, groups.size(), "a review changes nothing a reader sees");
        assertEquals(new DocumentChanges("kycA", "KYC amendment kycA", "https://x/documents/kycA", 2, 0, 1), groups.get(0));
        assertEquals(1, groups.get(1).changed());
    }

    static SiteChangeView change(String code, String kind, String doc) {
        return new SiteChangeView(code, "Duty " + code, kind, null, Instant.parse("2026-12-20T00:00:00Z"), null, doc, "KYC amendment " + doc);
    }

    static Digest digest(List<DocumentChanges> changes, List<DueItem> due, int more) {
        return new Digest("NBFC", TODAY, changes, false, due, more, due.size() + more, LocalDate.of(2026, 12, 22), "https://rbi.example.com");
    }

    @Test
    void theWeeklyEmailSaysWhatChangedAndWhatIsDueAndLinksToTheStopPage() {
        Digest d = digest(List.of(new DocumentChanges("kycA", "KYC <Amendment> & more", "https://rbi.example.com/documents/kycA", 2, 1, 0)),
                List.of(new DueItem(LocalDate.of(2027, 1, 15), "File the return", "KYC Directions", "12", "Passed automatic checks · not read by a person",
                        "https://rbi.example.com/documents/kyc")), 3);
        OutgoingMail m = DigestEmails.digest("asha@example.com", d, STOP_PAGE, UNSUB);
        assertEquals("RBI Simplify weekly for NBFC: 1 document changed your register, 4 duties due in 30 days", m.subject());
        assertEquals("<" + UNSUB + ">", m.headers().get("List-Unsubscribe"));
        assertEquals("List-Unsubscribe=One-Click", m.headers().get("List-Unsubscribe-Post"));
        assertTrue(m.text().contains("- KYC <Amendment> & more: 2 duties added, 1 changed\n  https://rbi.example.com/documents/kycA"));
        assertTrue(m.text().contains("- 15 Jan 2027: File the return (KYC Directions, para 12). Passed automatic checks · not read by a person."));
        assertTrue(m.text().contains(DigestEmails.CHECK_LINE));
        assertFalse(m.text().contains("left out: no automatic check"), "nothing was left out");
        assertTrue(m.text().contains("And 3 more: https://rbi.example.com/obligations"));
        assertTrue(m.text().contains("Independent site, not affiliated with RBI. RBI text read on 22 Dec 2026."));
        assertTrue(m.text().contains("Stop these emails: " + STOP_PAGE), "the link opens the stop page, not the API");
        assertFalse(m.text().contains(UNSUB), "the one-click address is in the header only");
        assertTrue(m.text().contains(DigestEmails.KEEP_LINE));
        assertTrue(m.html().contains("KYC &lt;Amendment&gt; &amp; more"), "HTML is escaped");
        assertFalse(m.html().contains("<Amendment>"));
        assertTrue(m.html().contains("href=\"https://rbi.example.com/digest/stop?token=abc\""));
        assertFalse(m.html().contains("/api/digest/unsubscribe"));
    }

    @Test
    void aQuietWeekIsNothingNew() {
        assertTrue(digest(List.of(), List.of(), 0).nothingNew());
        List<DueItem> one = List.of(new DueItem(TODAY, "t", "d", null, "RBI text", null));
        Digest dueOnly = digest(List.of(), one, 0);
        assertFalse(dueOnly.nothingNew(), "a duty that came into the window is new");
        assertTrue(new Digest("NBFC", TODAY, List.of(), false, one, 0, 0, null, "https://x").nothingNew(),
                "a duty already in last week's email is not");
        assertTrue(DigestEmails.digest("a@b.in", dueOnly, STOP_PAGE, UNSUB).text().contains("No changes to your register."));
    }

    @Test
    void theConfirmEmailHasTheLinkAndWhatIsKept() {
        OutgoingMail m = DigestEmails.confirm("asha@example.com", "NBFC", "https://rbi.example.com/digest/confirm?token=t", null);
        assertEquals(DigestEmails.CONFIRM_SUBJECT, m.subject());
        assertTrue(m.text().contains("https://rbi.example.com/digest/confirm?token=t"));
        assertTrue(m.text().contains("for NBFC"));
        assertTrue(m.text().contains("press Confirm"));
        assertTrue(m.text().contains(DigestEmails.KEEP_LINE));
        assertTrue(m.html().contains("<a href=\"https://rbi.example.com/digest/confirm?token=t\">"));
        assertTrue(m.headers().isEmpty());
    }

    @Test
    void readersLinksOpenTheSitePagesAndOnlyTheHeaderPointsAtTheApi() {
        String t = DigestTokens.generate();
        DigestLinks links = new DigestLinks(new com.eqomply.rbisimplify.common.PublicLinks("https://rbi.example.com/"));
        assertEquals("https://rbi.example.com/digest/confirm?token=" + t, links.confirmPage(t));
        assertEquals("https://rbi.example.com/digest/stop?token=" + t, links.stopPage(t));
        assertEquals("https://rbi.example.com/api/digest/unsubscribe?token=" + t, links.oneClick(t));
        assertNull(new DigestLinks(new com.eqomply.rbisimplify.common.PublicLinks("")).confirmPage(t));
    }

    @Test
    void anOldGetLinkOnlyRedirectsToThePageOnThisSite() {
        String t = DigestTokens.generate();
        var r = DigestController.toPage(DigestLinks.CONFIRM_PAGE, t);
        assertEquals(303, r.getStatusCode().value());
        assertEquals("/digest/confirm?token=" + t, r.getHeaders().getLocation().toString());
        assertEquals("/digest/stop", DigestController.toPage(DigestLinks.STOP_PAGE, "https://evil.example/\r\nSet-Cookie: x")
                .getHeaders().getLocation().toString(), "only a token's shape is carried");
        assertEquals("/digest/stop", DigestController.toPage(DigestLinks.STOP_PAGE, null).getHeaders().getLocation().toString());
    }

    @Test
    void onlyTheSetupAnswersAreKept() throws Exception {
        ObjectMapper json = new ObjectMapper();
        var schema = json.readTree("{\"fields\":[{\"key\":\"layer\"},{\"key\":\"activities\"},{\"key\":\"takesDeposits\"}]}");
        var sent = json.readTree("{\"entityType\":\"NBFC\",\"layer\":\"Middle Layer\",\"activities\":[\"goldLoan\",{\"x\":1},null],"
                + "\"takesDeposits\":false,\"name\":\"Asha Rao\",\"phone\":\"98200 00000\",\"layerNote\":{\"a\":\"b\"}}");
        assertEquals(json.readTree("{\"entityType\":\"NBFC\",\"layer\":\"Middle Layer\",\"activities\":[\"goldLoan\"],\"takesDeposits\":false}"),
                DigestSubscriptions.answersOnly(sent, schema));
        assertEquals(json.readTree("{\"entityType\":\"NBFC\"}"), DigestSubscriptions.answersOnly(sent, null));
    }
}
