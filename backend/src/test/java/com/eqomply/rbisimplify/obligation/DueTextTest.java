package com.eqomply.rbisimplify.obligation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The same cases as frontend/src/api/format.test.ts and dueDates.test.ts, so exports say what the site says. */
class DueTextTest {
    static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

    static DueRule rule(DueKind kind, DueFrequency f, Integer within, String event, String dueOn, String from, String text, String para) {
        return new DueRule(kind, f, within, event, dueOn == null ? null : LocalDate.parse(dueOn), from == null ? null : LocalDate.parse(from),
                null, text, para);
    }

    static DueRule rec(DueFrequency f, String text) { return rule(DueKind.RECURRING, f, null, text, null, null, text, null); }

    static DueRule rec(DueFrequency f, String text, String from) { return rule(DueKind.RECURRING, f, null, text, null, from, text, null); }

    static Stream<Arguments> words() {
        return Stream.of(
                Arguments.of(rule(DueKind.FIXED, null, null, null, "2027-03-31", null, null, null), "Due 31 Mar 2027"),
                Arguments.of(rule(DueKind.FIXED, null, null, null, "2026-12-26", null, null, null), "Due 26 Dec 2026"),
                Arguments.of(rule(DueKind.FIXED, null, null, null, "2026-03-31", null, null, null), "Date passed: 31 Mar 2026"),
                Arguments.of(rule(DueKind.FIXED, null, null, null, null, null, null, "4"), "Undated: check para 4"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.QUARTERLY, null, null, null, null, "Quarterly", null), "Every quarter"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.HALF_YEARLY, null, null, null, null, null, null), "Every six months"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.ANNUAL, null, null, null, null, null, null), "Every year"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.MONTHLY, null, "by the 10th", null, null, "Monthly, by the 10th", null),
                        "Every month, by the 10th"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.WEEKLY, null, "Every Friday", null, null, "Every Friday", null), "Every Friday"),
                Arguments.of(rule(DueKind.RECURRING, null, null, "once in three years", null, null, "once in three years", null),
                        "Once in three years"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.MONTHLY, null, null, null, "2027-04-01", null, null), "Every month, from 1 Apr 2027"),
                Arguments.of(rule(DueKind.RECURRING, DueFrequency.MONTHLY, null, null, null, "2026-04-01", null, null), "Every month"),
                Arguments.of(rule(DueKind.EVENT, null, 14, "the transfer", null, null, null, null), "Within 14 days of the transfer"),
                Arguments.of(rule(DueKind.EVENT, null, 30, null, null, null, null, null), "Within 30 days"),
                Arguments.of(rule(DueKind.EVENT, null, 1, null, null, null, null, null), "Within 1 day"),
                Arguments.of(rule(DueKind.EVENT, null, null, "at sanction", null, null, null, null), "At sanction"),
                Arguments.of(rule(DueKind.ONGOING, null, null, null, null, null, null, null), "Ongoing"),
                Arguments.of(rule(DueKind.ONGOING, null, null, null, null, "2026-04-01", null, null), "Ongoing from 1 Apr 2026"),
                Arguments.of(rule(DueKind.TAKES_EFFECT, null, null, null, null, "2027-04-01", null, null), "Takes effect 1 Apr 2027"),
                Arguments.of(rule(DueKind.TAKES_EFFECT, null, null, null, null, "2025-11-28", null, null), "In effect from 28 Nov 2025"),
                Arguments.of(rule(DueKind.UNDATED, null, null, null, null, null, null, "12"), "Undated: check para 12"),
                Arguments.of(rule(DueKind.UNDATED, null, null, null, null, null, null, null), "Undated: check the text"));
    }

    @ParameterizedTest
    @MethodSource("words")
    void saysWhenADutyIsDueInTheSiteWords(DueRule r, String expected) {
        assertEquals(expected, DueText.of(r, TODAY));
    }

    @Test
    void addsTheReferenceDateAndReadsNullAsUndated() {
        DueRule r = rule(DueKind.RECURRING, DueFrequency.ANNUAL, null, null, null, null, null, null).withSource(null, null, "31 March");
        assertEquals("Every year · Figures as on 31 March", DueText.withReference(r, TODAY));
        assertEquals("Undated: check the text", DueText.of(null, TODAY));
        assertEquals("1 Jan 2027", DueText.date(LocalDate.of(2027, 1, 1)));
    }

    static Stream<Arguments> nextDates() {
        return Stream.of(
                Arguments.of(rec(DueFrequency.MONTHLY, "Monthly, by the 7th"), "2027-01-07"),
                Arguments.of(rec(DueFrequency.MONTHLY, "Monthly, by the 28th"), "2026-12-28"),
                Arguments.of(rec(DueFrequency.MONTHLY, "by the 26th"), "2026-12-26"),
                Arguments.of(rec(DueFrequency.MONTHLY, "5th of each month"), "2027-01-05"),
                Arguments.of(rec(DueFrequency.MONTHLY, "Before the 20th of each month"), "2027-01-19"),
                Arguments.of(rec(DueFrequency.MONTHLY, "by the 31st"), "2026-12-31"),
                Arguments.of(rec(DueFrequency.QUARTERLY, "By the 15th of the month after each quarter"), "2027-01-15"),
                Arguments.of(rec(DueFrequency.QUARTERLY, "By the 15th after each quarter"), "2027-01-15"),
                Arguments.of(rec(DueFrequency.QUARTERLY, "Branch updates by the 10th day after each quarter"), "2027-01-10"),
                Arguments.of(rec(DueFrequency.HALF_YEARLY, "By the 15th of the month after each half-year"), "2027-04-15"),
                Arguments.of(rec(DueFrequency.ANNUAL, "By September 30 each year"), "2027-09-30"),
                Arguments.of(rec(DueFrequency.ANNUAL, "by the 30th of June"), "2027-06-30"),
                Arguments.of(rec(DueFrequency.ANNUAL, "Before July 31 each year"), "2027-07-30"),
                Arguments.of(rec(DueFrequency.ANNUAL, "June 30 each year", "2027-07-01"), "2028-06-30"),
                Arguments.of(rec(DueFrequency.MONTHLY, "by the 7th", "2027-03-10"), "2027-04-07"),
                Arguments.of(rec(DueFrequency.HALF_YEARLY, "June 15 and December 15"), "2027-06-15"),
                Arguments.of(rec(DueFrequency.HALF_YEARLY, "April 30 and October 31"), "2027-04-30"),
                Arguments.of(rec(DueFrequency.QUARTERLY, "15 July, 15 October, 15 January, 15 April"), "2027-01-15"),
                Arguments.of(rec(DueFrequency.QUARTERLY, "Quarterly, by the 7th of the following month"), "2027-01-07"),
                Arguments.of(rec(DueFrequency.MONTHLY, "9th, 16th, 23rd and last day of each month"), null),
                Arguments.of(rec(DueFrequency.MONTHLY, "Monthly, within 7 working days"), null),
                Arguments.of(rec(DueFrequency.MONTHLY, "First 10 working days of each month"), null),
                Arguments.of(rec(DueFrequency.ANNUAL, "Every year, as on March 31"), null),
                Arguments.of(rec(DueFrequency.ANNUAL, "Each year after March 31"), null),
                Arguments.of(rec(DueFrequency.HALF_YEARLY, "Half-yearly, as on March 31 and September 30"), null),
                Arguments.of(rec(DueFrequency.ANNUAL, "March 31 and September 30"), null),
                Arguments.of(rec(DueFrequency.QUARTERLY, "Quarter ending March 2026"), null),
                Arguments.of(rec(DueFrequency.MONTHLY, "On the 15th and last day of each month"), null),
                Arguments.of(rec(DueFrequency.QUARTERLY, "15 days after each quarter"), null),
                Arguments.of(rec(DueFrequency.QUARTERLY, "Quarterly, by the 15th"), null),
                Arguments.of(rec(DueFrequency.HALF_YEARLY, "Half-yearly, by the 15th"), null),
                Arguments.of(rec(DueFrequency.MONTHLY, "by the 15th of each quarter"), null),
                Arguments.of(rec(DueFrequency.WEEKLY, "by the 7th"), null),
                Arguments.of(rec(DueFrequency.QUARTERLY, "Quarterly"), null),
                Arguments.of(rule(DueKind.RECURRING, null, null, null, null, null, "by the 7th", null), null));
    }

    @ParameterizedTest
    @MethodSource("nextDates")
    void datesARepeatingDutyOnlyWhenItsWordingDoes(DueRule r, String expected) {
        assertEquals(expected == null ? null : LocalDate.parse(expected), DueText.nextDueOn(r, TODAY));
    }

    @Test
    void theDueDateIsTheFixedDateOrTheNextRepeat() {
        assertEquals(LocalDate.of(2027, 1, 10), DueText.dueDateOf(rule(DueKind.FIXED, null, null, null, "2027-01-10", null, null, null), TODAY));
        assertEquals(LocalDate.of(2027, 1, 7), DueText.dueDateOf(rec(DueFrequency.MONTHLY, "by the 7th"), TODAY));
        assertNull(DueText.dueDateOf(rule(DueKind.ONGOING, null, null, null, null, null, null, null), TODAY));
        assertNull(DueText.dueDateOf(null, TODAY));
    }

    @Test
    void labelsAndSourceTagsReadAsOnTheSite() {
        assertEquals("Board approval", DutyLabels.dutyType("board_approval"));
        assertEquals("Audit Committee of the Board, Chief Compliance Officer", DutyLabels.functions(java.util.List.of("acb", "cco")));
        assertEquals("Half-yearly", DutyLabels.frequency("half_yearly"));
        assertEquals("", DutyLabels.dutyType("nonsense"));
        var zone = java.time.ZoneId.of("Asia/Kolkata");
        assertEquals("AI draft · not checked", SourceTagText.of(new SourceTag(SourceTag.Kind.AI_UNCHECKED, null, null), zone));
        assertEquals("Passed automatic checks · not read by a person",
                SourceTagText.of(new SourceTag(SourceTag.Kind.AUTO_CHECKED, null, null), zone));
        assertEquals("Checked by an editor · 20 Dec 2026 · para 5.2(b)", SourceTagText.of(new SourceTag(SourceTag.Kind.REVIEWED, "asha@example.com",
                java.time.Instant.parse("2026-12-19T20:00:00Z"), "Para 5.2(b)"), zone), "the editor's login is never shown");
        assertEquals("Checked by an editor · 20 Dec 2026 · Ch IV, 2(1)(b)", SourceTagText.of(new SourceTag(SourceTag.Kind.REVIEWED, null,
                java.time.Instant.parse("2026-12-19T20:00:00Z"), "Ch IV, 2(1)(b)"), zone));
        assertEquals("Checked by an editor", SourceTagText.of(new SourceTag(SourceTag.Kind.REVIEWED, null, null), zone), "missing parts are left out");
        assertEquals("RBI text", SourceTagText.of(new SourceTag(SourceTag.Kind.RBI_TEXT, null, null), zone));
        assertEquals("Our mapping", SourceTagText.of(new SourceTag(SourceTag.Kind.OUR_MAPPING, null, null), zone));
    }
}
