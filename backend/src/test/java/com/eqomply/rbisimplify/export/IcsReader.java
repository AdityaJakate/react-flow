package com.eqomply.rbisimplify.export;

import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * A small RFC 5545 reader for tests: checks line ends and the 75-octet limit, unfolds, and returns the calendar's
 * events as property maps with TEXT values unescaped. Throws on anything malformed.
 */
public final class IcsReader {
    private IcsReader() {}

    public record Calendar(Map<String, String> properties, List<Map<String, String>> events) {}

    public static Calendar read(String ics) {
        if (!ics.endsWith("\r\n")) throw new IllegalStateException("must end with CRLF");
        String[] physical = ics.substring(0, ics.length() - 2).split("\r\n", -1);
        List<String> lines = new ArrayList<>();
        for (String p : physical) {
            if (p.contains("\n") || p.contains("\r")) throw new IllegalStateException("bare line break in: " + p);
            if (p.getBytes(StandardCharsets.UTF_8).length > 75) throw new IllegalStateException("over 75 octets: " + p);
            if (p.startsWith(" ") || p.startsWith("\t")) {
                if (lines.isEmpty()) throw new IllegalStateException("continuation first");
                lines.set(lines.size() - 1, lines.get(lines.size() - 1) + p.substring(1));
            } else lines.add(p);
        }
        if (!"BEGIN:VCALENDAR".equals(lines.get(0)) || !"END:VCALENDAR".equals(lines.get(lines.size() - 1)))
            throw new IllegalStateException("not a calendar");
        Map<String, String> cal = new LinkedHashMap<>();
        List<Map<String, String>> events = new ArrayList<>();
        Map<String, String> current = null;
        for (String line : lines.subList(1, lines.size() - 1)) {
            if (line.equals("BEGIN:VEVENT")) { if (current != null) throw new IllegalStateException("nested"); current = new LinkedHashMap<>(); continue; }
            if (line.equals("END:VEVENT")) { events.add(current); current = null; continue; }
            int colon = line.indexOf(':');
            if (colon < 1) throw new IllegalStateException("no name: " + line);
            String name = line.substring(0, colon), value = unescape(line.substring(colon + 1));
            (current == null ? cal : current).put(name, value);
        }
        if (current != null) throw new IllegalStateException("unclosed event");
        return new Calendar(cal, events);
    }

    static String unescape(String v) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '\\' && i + 1 < v.length()) {
                char n = v.charAt(++i);
                out.append(n == 'n' || n == 'N' ? '\n' : n);
            } else out.append(c);
        }
        return out.toString();
    }
}
