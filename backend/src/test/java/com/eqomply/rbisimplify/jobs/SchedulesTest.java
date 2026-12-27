package com.eqomply.rbisimplify.jobs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SchedulesTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0 0 */6 * * *   | Every 6 hours",
            "0 0 0/6 * * *   | Every 6 hours",
            "0 0 * * * *     | Every hour",
            "0 0 */1 * * *   | Every hour",
            "0 */15 * * * *  | Every 15 minutes",
            "0 30 1 * * *    | Every day at 01:30 IST",
            "0 30 3 * * ?    | Every day at 03:30 IST",
            "0 0 9 * * MON   | Every Monday at 09:00 IST",
            "0 30 7 * * SUN  | Every Sunday at 07:30 IST",
            "0 0 9 * * MON-FRI | Cron: 0 0 9 * * MON-FRI",
            "0 0 */2 * * MON | Cron: 0 0 */2 * * MON",
            "0 15 */6 * * *  | Cron: 0 15 */6 * * *",
            "not a cron      | Cron: not a cron",
    })
    void describesCommonSchedulesInWords(String cron, String words) {
        assertEquals(words, Schedules.describe(cron.trim()));
    }

    @Test
    void nextRunIsReadInIndiaTime() {
        // 26 Dec 2026, 20:00 UTC is 27 Dec, 01:30 IST exactly; the next 01:30 IST is a day later.
        assertEquals(Optional.of(Instant.parse("2026-12-27T20:00:00Z")),
                Schedules.nextRun("0 30 1 * * *", Instant.parse("2026-12-26T20:00:00Z")));
        assertEquals(Optional.of(Instant.parse("2026-12-26T20:00:00Z")),
                Schedules.nextRun("0 30 1 * * *", Instant.parse("2026-12-26T19:59:00Z")));
        assertEquals(Optional.empty(), Schedules.nextRun("-", Instant.EPOCH));
    }
}
