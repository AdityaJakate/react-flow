package com.eqomply.rbisimplify.digest;

import com.eqomply.rbisimplify.common.PublicLinks;
import org.springframework.stereotype.Component;

/**
 * The weekly email's links. Readers' links open the site's confirm and stop pages, which change nothing until the
 * reader presses the button there: mail scanners (Outlook Safe Links and the like) open every link in an email by
 * themselves. Only the List-Unsubscribe header points at the API, for mail apps' RFC 8058 one-click POST.
 */
@Component
public class DigestLinks {
    /** The frontend's page with a Confirm button, which posts to {@code POST /api/digest/confirm}. */
    public static final String CONFIRM_PAGE = "/digest/confirm";
    /** The frontend's page with a Stop button, which posts to {@code POST /api/digest/unsubscribe}. */
    public static final String STOP_PAGE = "/digest/stop";
    static final String ONE_CLICK = "/api/digest/unsubscribe";
    static final String TOKEN = "token";

    private final PublicLinks links;

    public DigestLinks(PublicLinks links) { this.links = links; }

    /** PUBLIC_BASE_URL/digest/confirm?token=…, or null when PUBLIC_BASE_URL is not set. */
    public String confirmPage(String token) { return links.withParam(CONFIRM_PAGE, TOKEN, token); }

    /** PUBLIC_BASE_URL/digest/stop?token=…, or null when PUBLIC_BASE_URL is not set. */
    public String stopPage(String token) { return links.withParam(STOP_PAGE, TOKEN, token); }

    /** PUBLIC_BASE_URL/api/digest/unsubscribe?token=…, for the List-Unsubscribe header only. */
    public String oneClick(String token) { return links.withParam(ONE_CLICK, TOKEN, token); }
}
