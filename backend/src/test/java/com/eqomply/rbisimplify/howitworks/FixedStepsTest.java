package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.crosswalk.CrosswalkBackfill;
import com.eqomply.rbisimplify.digest.DigestJob;
import com.eqomply.rbisimplify.digest.DigestSettings;
import com.eqomply.rbisimplify.faq.FaqLinkBackfill;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Kind;
import com.eqomply.rbisimplify.howitworks.HowItWorks.Step;
import com.eqomply.rbisimplify.obligation.ClassificationBackfill;
import com.eqomply.rbisimplify.obligation.TrustBackfill;
import com.eqomply.rbisimplify.returns.ReturnLinkBackfill;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FixedStepsTest {
    final MockEnvironment env = new MockEnvironment();
    final DigestSettings digest = mock(DigestSettings.class);

    Map<String, Step> steps() {
        return new FixedSteps(env, HowItWorksServiceTest.CLOCK, mock(TrustBackfill.class), mock(ClassificationBackfill.class),
                mock(CrosswalkBackfill.class), mock(ReturnLinkBackfill.class), mock(FaqLinkBackfill.class), mock(DigestJob.class),
                digest).all();
    }

    @Test
    void aBackfillOnItsTimerSaysWhenItRunsNext() {
        Step trust = steps().get(FixedSteps.TRUST_CHECK);
        assertEquals("0 0 5 * * *", trust.cron());
        assertTrue(trust.scheduled());
        assertEquals("Every day at 05:00 IST, and at start-up.", trust.when());
        assertEquals(Instant.parse("2026-12-27T23:30:00Z"), trust.nextRunAt(), "05:00 IST on the 28th");
    }

    @Test
    void aDisabledOrUnreadableCronRunsAtStartUpOnly() {
        env.setProperty("app.trust.cron", "-");
        env.setProperty("app.crosswalk.cron", "not a cron");
        Map<String, Step> all = steps();
        for (String id : List.of(FixedSteps.TRUST_CHECK, FixedSteps.CROSSWALK)) {
            Step s = all.get(id);
            assertNull(s.cron(), id);
            assertFalse(s.scheduled(), id);
            assertNull(s.nextRunAt(), id);
            assertEquals("At start-up only.", s.when(), id);
        }
        assertTrue(all.get(FixedSteps.SORTING).scheduled(), "the others keep their timers");
    }

    @Test
    void aBackfillSwitchedOffIsTurnedOff() {
        env.setProperty("app.trust.backfill-enabled", "false");
        Step sorting = steps().get(FixedSteps.SORTING);
        assertFalse(sorting.scheduled());
        assertNull(sorting.nextRunAt());
        assertEquals("Turned off on this server.", sorting.when());
    }

    @Test
    void theWeeklyEmailWhenItIsNotEnabled() {
        when(digest.cron()).thenReturn(DigestSettings.DEFAULT_CRON);
        when(digest.enabled()).thenReturn(false);
        when(digest.missing()).thenReturn(List.of("DIGEST_ENABLED"));
        Step email = steps().get(FixedSteps.WEEKLY_EMAIL);
        assertEquals("Turned off on this server.", email.when());
        assertFalse(email.scheduled());
        assertFalse(email.available());
        assertNull(email.nextRunAt());
        assertEquals("Not set up: DIGEST_ENABLED.", email.unavailableReason());
    }

    @Test
    void theWeeklyEmailWhenItIsEnabled() {
        when(digest.cron()).thenReturn(DigestSettings.DEFAULT_CRON);
        when(digest.enabled()).thenReturn(true);
        when(digest.available()).thenReturn(true);
        Step email = steps().get(FixedSteps.WEEKLY_EMAIL);
        assertEquals("Every Monday at 08:00 IST.", email.when());
        assertTrue(email.scheduled());
        assertEquals(Instant.parse("2026-12-28T02:30:00Z"), email.nextRunAt());
    }

    @Test
    void theWeeklyEmailWithADisabledCronHasNoStartUpRun() {
        when(digest.cron()).thenReturn("-");
        when(digest.enabled()).thenReturn(true);
        when(digest.available()).thenReturn(true);
        Step email = steps().get(FixedSteps.WEEKLY_EMAIL);
        assertNull(email.cron());
        assertFalse(email.scheduled());
        assertNull(email.nextRunAt());
        assertEquals("Turned off on this server.", email.when());
    }

    @Test
    void everyFixedStepHasItsKind() {
        Map<String, Step> all = steps();
        for (String id : List.of(FixedSteps.TRUST_CHECK, FixedSteps.SORTING, FixedSteps.CROSSWALK, FixedSteps.RETURN_LINKS,
                FixedSteps.FAQ_LINKS, FixedSteps.WEEKLY_EMAIL))
            assertEquals(Kind.TIMER, all.get(id).kind(), id);
        assertEquals(Kind.PERSON, all.get(FixedSteps.EDITOR_REVIEW).kind());
        assertEquals(Kind.PERSON, all.get(FixedSteps.PUBLISHING).kind());
        assertEquals(Kind.READERS, all.get(FixedSteps.READERS).kind());
        assertEquals(9, all.size());
    }

    @Test
    void faqLinksRunByThemselvesWithoutACron() {
        Step faq = steps().get(FixedSteps.FAQ_LINKS);
        assertNull(faq.cron());
        assertTrue(faq.scheduled(), "it runs at every start-up and after every RBI import");
    }
}
