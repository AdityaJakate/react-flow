package com.eqomply.rbisimplify.jobs;

import org.springframework.scheduling.support.CronExpression;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns the cron expressions in application.yml into plain words and next run times. Schedules run in India time. */
public final class Schedules {
    public static final String ZONE_ID = "Asia/Kolkata";
    static final ZoneId ZONE = ZoneId.of(ZONE_ID);
    /** A step from zero, such as every 6 (written with a star or a 0 before the slash). */
    private static final Pattern STEP = Pattern.compile("^(?:\\*|0)/(\\d{1,2})$");

    private Schedules() {}

    /** "Every 6 hours", "Every day at 01:30 IST", or "Cron: {expr}" for anything less common. */
    public static String describe(String cron) {
        String fallback = "Cron: " + cron;
        if (cron == null || !CronExpression.isValidExpression(cron)) return fallback;
        String[] f = cron.trim().split("\\s+");
        if (f.length != 6 || !f[0].equals("0") || !everyDay(f[3], f[4], f[5])) return fallback;
        String minute = f[1], hour = f[2];
        if (isNumber(minute) && isNumber(hour)) {
            return "Every day at %02d:%02d IST".formatted(Integer.parseInt(hour), Integer.parseInt(minute));
        }
        if (minute.equals("0") && hour.equals("*")) return "Every hour";
        if (minute.equals("0")) return step(hour).map(n -> n == 1 ? "Every hour" : "Every " + n + " hours").orElse(fallback);
        if (hour.equals("*")) return step(minute).map(n -> n == 1 ? "Every minute" : "Every " + n + " minutes").orElse(fallback);
        return fallback;
    }

    /** When the schedule fires next after now, or empty when the expression can't be read. */
    public static Optional<Instant> nextRun(String cron, Instant now) {
        if (cron == null || !CronExpression.isValidExpression(cron)) return Optional.empty();
        return Optional.ofNullable(CronExpression.parse(cron).next(now.atZone(ZONE))).map(ZonedDateTime::toInstant);
    }

    private static boolean everyDay(String dayOfMonth, String month, String dayOfWeek) {
        return isAny(dayOfMonth) && month.equals("*") && isAny(dayOfWeek);
    }

    private static boolean isAny(String field) { return field.equals("*") || field.equals("?"); }

    private static boolean isNumber(String field) { return field.matches("\\d{1,2}"); }

    private static Optional<Integer> step(String field) {
        Matcher m = STEP.matcher(field);
        return m.matches() ? Optional.of(Integer.parseInt(m.group(1))) : Optional.empty();
    }
}
