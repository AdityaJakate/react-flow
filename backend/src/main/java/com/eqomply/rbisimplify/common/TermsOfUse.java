package com.eqomply.rbisimplify.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The version of the short terms of use readers see once, at their first export and at the weekly email sign-up. The
 * text is docs/terms-of-use.md, shown at /terms; change {@link #VERSION} whenever it changes.
 */
@RestController
public class TermsOfUse {
    public static final String VERSION = "2026-12-28";

    public record Terms(String version, String path) {}

    @GetMapping("/api/terms")
    public Terms terms() { return new Terms(VERSION, "/terms"); }
}
