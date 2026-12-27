package com.eqomply.rbisimplify.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Links to this site for places a reader opens outside it (emails, calendar events), built from PUBLIC_BASE_URL.
 * Only an http(s) address counts; anything else is treated as not set.
 */
@Component
public class PublicLinks {
    private final String base;

    public PublicLinks(@Value("${app.public-base-url:}") String base) {
        this.base = normalise(base);
    }

    static String normalise(String raw) {
        if (raw == null) return null;
        String b = raw.strip();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        String lower = b.toLowerCase(Locale.ROOT);
        boolean web = lower.startsWith("https://") || lower.startsWith("http://");
        return web && b.length() > lower.indexOf("//") + 2 && !b.contains(" ") ? b : null;
    }

    public boolean isSet() { return base != null; }

    /** The site's address without a trailing slash, or null when not set. */
    public String base() { return base; }

    /** The document's page here, or null when PUBLIC_BASE_URL is not set. */
    public String document(String code) {
        return base == null ? null : base + "/documents/" + encode(code);
    }

    /** An absolute link to a path here ("/api/digest/confirm") with one query parameter, or null when not set. */
    public String withParam(String path, String name, String value) {
        return base == null ? null : base + path + "?" + name + "=" + encode(value);
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
