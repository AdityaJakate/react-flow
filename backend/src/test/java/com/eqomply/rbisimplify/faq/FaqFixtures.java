package com.eqomply.rbisimplify.faq;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** The FAQ fixtures under /rbi (see each file's header for where its text was read). */
final class FaqFixtures {
    private FaqFixtures() {}

    static final String INDEX_URL = "https://www.rbi.org.in/Scripts/FAQDisplay.aspx";
    static final String ARCS_URL = "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=179";
    static final String NBFCS_URL = "https://www.rbi.org.in/Scripts/FAQDisplay.aspx?Id=92";

    static String index() { return read("/rbi/faq-index-part.html"); }

    static String arcs() { return read("/rbi/faq-179-arcs.html"); }

    static String nbfcs() { return read("/rbi/faq-92-nbfcs-part.html"); }

    static FaqPage arcsPage() { return FaqPageParser.parse(arcs(), ARCS_URL); }

    static FaqPage nbfcsPage() { return FaqPageParser.parse(nbfcs(), NBFCS_URL); }

    static String read(String resource) {
        try (InputStream in = FaqFixtures.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("missing fixture " + resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
